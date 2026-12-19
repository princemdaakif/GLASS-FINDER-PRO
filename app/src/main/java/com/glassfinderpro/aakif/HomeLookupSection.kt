package com.glassfinderpro.aakif

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicNone
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoCard
import com.glassfinderpro.aakif.ui.NeoChip
import com.glassfinderpro.aakif.ui.NeoDashedChip
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoStickerLabel
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic

/**
 * Search-first Home Screen for Glass Finder:
 * 1. Main focus search area with clear space above & below:
 *    - Large heading: "Find Tempered Glass"
 *    - ~68dp search box with 18sp text + larger mic and clear buttons
 *    - Autocomplete & Did-you-mean suggestions (unchanged behavior)
 *    - Full-width ~64dp "Find Glass" CTA button with 18sp bold text
 *    - Last 4 searches as quick chips below it (hidden when empty)
 * 2. Compact extras under a small "Phone updates" label:
 *    - Single rounded card with 3 tabs: Launches, Deals, By price
 *    - Only selected tab shown (4 compact 56dp items in 2 cols, 36dp photo, 13sp name)
 *    - Smaller price chips visible only inside "By price"
 *    - One small "View all" link for the selected tab
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeLookupSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    placeholderText: String = "e.g. Samsung A54, Vivo T5",
    voiceSearchEnabled: Boolean = true,
    isListening: Boolean = false,
    partialVoiceText: String = "",
    onVoiceClick: () -> Unit = {},
    onScanClick: (() -> Unit)? = null,
    showAutocompleteDropdown: Boolean = false,
    autocompleteSuggestions: List<AutocompletePhoneItem> = emptyList(),
    isLiveAutocompleteLoading: Boolean = false,
    onAutocompleteSelect: (AutocompletePhoneItem) -> Unit = {},
    onAutocompleteSearchDirect: (String) -> Unit = {},
    onDismissAutocomplete: () -> Unit = {},
    didYouMeanSuggestions: List<String> = emptyList(),
    onDidYouMeanClick: (String) -> Unit = {},
    onDismissDidYouMean: () -> Unit = {},
    onPasteClipboardClick: (() -> Unit)? = null,
    showPhoneUpdatesSection: Boolean = true,
    selectedPhoneUpdatesTab: PhoneUpdatesTab = PhoneUpdatesTab.LAUNCHES,
    onSelectPhoneUpdatesTab: (PhoneUpdatesTab) -> Unit = {},
    latestLaunches: List<LatestLaunchPhone> = emptyList(),
    isLatestLaunchesLoading: Boolean = false,
    onLatestLaunchClick: (String) -> Unit = {},
    onRetryLatestLaunches: () -> Unit = {},
    onViewAllLatestLaunches: () -> Unit = {},
    bestDeals: List<BestDealPhone> = emptyList(),
    bestDealsFetchedAtMs: Long = 0L,
    isBestDealsLoading: Boolean = false,
    onBestDealClick: (BestDealPhone) -> Unit = {},
    onRetryBestDeals: () -> Unit = {},
    onViewAllBestDeals: () -> Unit = {},
    selectedPriceBracket: PriceBracketOption = PriceBracketOption.DEFAULT,
    bestPhonesByPrice: List<BestPricePhone> = emptyList(),
    bestPhonesByPriceFetchedAtMs: Long = 0L,
    isBestPhonesByPriceLoading: Boolean = false,
    onSelectPriceBracket: (PriceBracketOption) -> Unit = {},
    onBestPricePhoneClick: (BestPricePhone) -> Unit = {},
    onRetryBestPhonesByPrice: () -> Unit = {},
    onViewAllBestPhonesByPrice: () -> Unit = {},
    onViewAllPhoneUpdates: ((PhoneUpdatesTab) -> Unit)? = null,
    recentSearches: List<RecentSearch> = emptyList(),
    onRecentSearchClick: (String) -> Unit = {},
    onDeleteRecentSearch: (String) -> Unit = {},
    onClearAllRecentSearches: () -> Unit = {},
    bottomSafePaddingOverride: Dp? = null,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val listState = rememberLazyListState()
    var isFocused by remember { mutableStateOf(false) }

    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = query, selection = TextRange(query.length)))
    }

    LaunchedEffect(query) {
        if (query != textFieldValue.text) {
            textFieldValue = TextFieldValue(text = query, selection = TextRange(query.length))
        }
    }

    val navBarBottomPadding = bottomSafePaddingOverride
        ?: WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val visibleRecents = remember(recentSearches) { recentSearches.take(4) }

    val isActive = isFocused || query.isNotEmpty()
    val inputShape = RoundedCornerShape(18.dp)
    val borderColor = when {
        isListening -> colors.error
        isActive -> colors.accent
        else -> colors.border
    }
    val borderWidth = if (isActive || isListening) 1.5.dp else 1.dp
    val leadingIconTint = when {
        isListening -> colors.error
        isActive -> colors.accent
        else -> colors.textSecondary
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_lookup_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .testTag("home_lookup_list"),
            contentPadding = PaddingValues(
                start = NeoDimens.ScreenPadding,
                end = NeoDimens.ScreenPadding,
                top = 28.dp,
                bottom = navBarBottomPadding + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // 1. BIG SEARCH HERO: Heading + ~68dp Input (18sp, large Mic & Clear) + ~64dp "Find Glass" + 4 Recent Chips
            item(key = "home_lookup_form", contentType = "lookup_form") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_hero")
                ) {
                    Text(
                        text = "Find Tempered Glass",
                        style = NeoTextStyles.ScreenTitle.copy(
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_search_heading")
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Search box ~68dp high with 18sp text and larger mic & clear buttons
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .testTag("home_search_input_card"),
                        shape = inputShape,
                        color = colors.card,
                        border = BorderStroke(borderWidth, borderColor),
                        shadowElevation = if (isFocused && !colors.isAmoled) 2.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Search,
                                contentDescription = if (isListening) "Listening" else "Phone model search",
                                tint = leadingIconTint,
                                modifier = Modifier.size(22.dp)
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (textFieldValue.text.isEmpty()) {
                                    Text(
                                        text = if (isListening) {
                                            partialVoiceText.ifBlank { "Listening…" }
                                        } else {
                                            placeholderText
                                        },
                                        style = NeoTextStyles.Body.copy(
                                            fontSize = 18.sp,
                                            lineHeight = 22.sp
                                        ),
                                        color = if (isListening) colors.accent else colors.textSecondary.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                BasicTextField(
                                    value = textFieldValue,
                                    onValueChange = { newVal ->
                                        textFieldValue = newVal
                                        onQueryChange(newVal.text)
                                    },
                                    singleLine = true,
                                    textStyle = NeoTextStyles.Body.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 18.sp,
                                        lineHeight = 22.sp
                                    ),
                                    cursorBrush = SolidColor(colors.accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            focusManager.clearFocus()
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            onSearch()
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("search_field_input")
                                        .onFocusChanged { isFocused = it.isFocused }
                                )
                            }

                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        onQueryChange("")
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("clear_search_query")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            if (onScanClick != null && !isListening) {
                                IconButton(
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        onScanClick()
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("home_inline_scan_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QrCodeScanner,
                                        contentDescription = "Scan IMEI or phone model",
                                        tint = colors.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            if (voiceSearchEnabled) {
                                Surface(
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                        onVoiceClick()
                                    },
                                    shape = RoundedCornerShape(13.dp),
                                    color = if (isListening) {
                                        colors.error.copy(alpha = 0.16f)
                                    } else {
                                        colors.secondaryCard
                                    },
                                    modifier = Modifier
                                        .size(50.dp)
                                        .testTag("voice_search_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                                            contentDescription = if (isListening) "Stop voice search" else "Voice search",
                                            tint = if (isListening) colors.error else colors.textPrimary,
                                            modifier = Modifier.size(25.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Optional manual Paste chip (reads clipboard ONLY on tap)
                    val showClipboardPaste = onPasteClipboardClick != null &&
                        isFocused && query.isEmpty() && !isListening
                    if (showClipboardPaste) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item(key = "paste_clipboard_chip", contentType = "action_chip") {
                                NeoDashedChip(
                                    label = "Paste",
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        onPasteClipboardClick?.invoke()
                                    },
                                    modifier = Modifier.testTag("paste_clipboard_chip"),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Autocomplete suggestions (unchanged behavior & list)
                    AnimatedVisibility(
                        visible = showAutocompleteDropdown &&
                            query.trim().length >= 2 &&
                            !isListening,
                        enter = fadeIn(tween(140)) + expandVertically(tween(160)),
                        exit = fadeOut(tween(100)) + shrinkVertically(tween(120))
                    ) {
                        SearchAutocompleteDropdown(
                            query = query,
                            suggestions = autocompleteSuggestions,
                            isLiveSearching = isLiveAutocompleteLoading,
                            onSelect = onAutocompleteSelect,
                            onSearchDirect = onAutocompleteSearchDirect,
                            onDismiss = onDismissAutocomplete,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Full-width ~64dp "Find Glass" button with 18sp bold text
                    Surface(
                        onClick = {
                            focusManager.clearFocus()
                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                            onSearch()
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = colors.accent,
                        contentColor = colors.onAccent,
                        shadowElevation = if (colors.isAmoled) 0.dp else 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .testTag("search_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Find Glass",
                                style = NeoTextStyles.Button.copy(
                                    fontSize = 18.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.2.sp
                                ),
                                color = colors.onAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (didYouMeanSuggestions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        NeoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("did_you_mean_card"),
                            cornerRadius = 16.dp,
                            backgroundColor = colors.secondaryCard,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                NeoStickerLabel(
                                    text = "Did you mean",
                                    backgroundColor = colors.accentContainer,
                                    textColor = colors.onAccentContainer,
                                    icon = Icons.Default.AutoAwesome
                                )
                                NeoIconButton(
                                    icon = Icons.Default.Close,
                                    contentDescription = "Dismiss suggestions",
                                    onClick = onDismissDidYouMean,
                                    size = 32.dp,
                                    iconSize = 15.dp,
                                    cornerRadius = 10.dp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    items = didYouMeanSuggestions,
                                    key = { it },
                                    contentType = { "did_you_mean_chip" }
                                ) { suggestion ->
                                    NeoChip(
                                        label = suggestion,
                                        selected = false,
                                        leadingIcon = Icons.Default.Search,
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            onDidYouMeanClick(suggestion)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Last 4 searches as quick chips (hidden when empty)
                    if (visibleRecents.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp)
                                .testTag("recent_searches_section")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = colors.textSecondary
                                )

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onClearAllRecentSearches()
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("clear_recent_searches_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Clear",
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = colors.accent
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("recent_searches_chips"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                visibleRecents.forEachIndexed { index, item ->
                                    Surface(
                                        onClick = {
                                            focusManager.clearFocus()
                                            performConfiguredHaptic(
                                                view,
                                                uiConfig.hapticStrength,
                                                isPrimaryAction = true
                                            )
                                            onRecentSearchClick(item.query)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.card,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .testTag("recent_search_chip_$index")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = 11.dp,
                                                vertical = 7.dp
                                            ),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.History,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = item.query,
                                                style = NeoTextStyles.Body.copy(
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 220.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. COMPACT EXTRAS: Single "Phone updates" card with Launches | Deals | By price tabs
            if (showPhoneUpdatesSection) {
                item(key = "home_phone_updates", contentType = "phone_updates") {
                    PhoneUpdatesHomeCard(
                        selectedTab = selectedPhoneUpdatesTab,
                        onSelectTab = { tab ->
                            focusManager.clearFocus()
                            onSelectPhoneUpdatesTab(tab)
                        },
                        launches = latestLaunches,
                        isLaunchesLoading = isLatestLaunchesLoading,
                        onLaunchClick = { modelName ->
                            focusManager.clearFocus()
                            onLatestLaunchClick(modelName)
                        },
                        onRetryLaunches = {
                            focusManager.clearFocus()
                            onRetryLatestLaunches()
                        },
                        deals = bestDeals,
                        dealsFetchedAtMs = bestDealsFetchedAtMs,
                        isDealsLoading = isBestDealsLoading,
                        onDealClick = { deal ->
                            focusManager.clearFocus()
                            onBestDealClick(deal)
                        },
                        onRetryDeals = {
                            focusManager.clearFocus()
                            onRetryBestDeals()
                        },
                        selectedPriceBracket = selectedPriceBracket,
                        pricePhones = bestPhonesByPrice,
                        priceFetchedAtMs = bestPhonesByPriceFetchedAtMs,
                        isPriceLoading = isBestPhonesByPriceLoading,
                        onSelectPriceBracket = { bracket ->
                            focusManager.clearFocus()
                            onSelectPriceBracket(bracket)
                        },
                        onPricePhoneClick = { phone ->
                            focusManager.clearFocus()
                            onBestPricePhoneClick(phone)
                        },
                        onRetryPrice = {
                            focusManager.clearFocus()
                            onRetryBestPhonesByPrice()
                        },
                        onViewAllClick = { tab ->
                            focusManager.clearFocus()
                            if (onViewAllPhoneUpdates != null) {
                                onViewAllPhoneUpdates(tab)
                            } else {
                                when (tab) {
                                    PhoneUpdatesTab.LAUNCHES -> onViewAllLatestLaunches()
                                    PhoneUpdatesTab.DEALS -> onViewAllBestDeals()
                                    PhoneUpdatesTab.BY_PRICE -> onViewAllBestPhonesByPrice()
                                }
                            }
                        },
                        modifier = Modifier.padding(top = 28.dp)
                    )
                }
            }
        }
    }
}
