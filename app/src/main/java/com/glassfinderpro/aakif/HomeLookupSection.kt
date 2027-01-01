package com.glassfinderpro.aakif

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoCard
import com.glassfinderpro.aakif.ui.NeoChip
import com.glassfinderpro.aakif.ui.NeoDashedChip
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoStickerLabel
import com.glassfinderpro.aakif.ui.PremiumGradientCard
import com.glassfinderpro.aakif.ui.PremiumPrimaryButton
import com.glassfinderpro.aakif.ui.theme.InterFontFamily
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic

/**
 * Search-first Home Screen for **Glass Finder** (*Developed by Mohammed Aakif*):
 * - Sleek elevated card containing "Find tempered glass", tonal search bar + voice mic tile,
 *   and full-width pill "Find glass" CTA
 * - Recent searches (up to 4 quick chips, hidden when empty)
 * - "Phone updates" panel card with Launches | Deals | By price switch & full-width phone rows
 * - Quiet footer: "Developed by Mohammed Aakif"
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
    onLatestLaunchPhoneClick: ((LatestLaunchPhone) -> Unit)? = null,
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
    val inputShape = RoundedCornerShape(16.dp)
    val borderColor = when {
        isListening -> colors.error
        isActive -> colors.accent
        else -> colors.border.copy(alpha = if (colors.isDark) 0.75f else 0.55f)
    }
    val borderWidth = if (isActive || isListening) 1.5.dp else 1.dp
    val leadingIconTint = when {
        isListening -> colors.error
        isActive -> colors.accent
        else -> colors.textSecondary
    }
    val searchFieldFill = if (colors.isDark && !colors.isAmoled) {
        Color(0xFF1F2A42)
    } else {
        colors.secondaryCard
    }
    val searchBgBrush = Brush.verticalGradient(listOf(searchFieldFill, searchFieldFill))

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
                start = 18.dp,
                end = 18.dp,
                top = 10.dp,
                bottom = navBarBottomPadding + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // 1. SEARCH HERO CARD: Title + 58dp Tonal Search Bar + 56dp Pill "Find glass" Button + Recent Chips
            item(key = "home_lookup_form", contentType = "lookup_form") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_hero")
                ) {
                    PremiumGradientCard(
                        cornerRadius = 26.dp,
                        contentPadding = PaddingValues(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Find tempered glass",
                            style = NeoTextStyles.ScreenTitle.copy(
                                fontFamily = InterFontFamily,
                                fontSize = 22.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_search_heading")
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Tonal search bar: height 58.dp, radius 16.dp, search icon, clear, 42.dp rounded mic tile
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clip(inputShape)
                                .background(searchBgBrush)
                                .border(borderWidth, borderColor, inputShape)
                                .testTag("home_search_input_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Search,
                                    contentDescription = if (isListening) "Listening" else "Phone model search",
                                    tint = leadingIconTint,
                                    modifier = Modifier.size(20.dp)
                                )

                                Spacer(modifier = Modifier.width(10.dp))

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
                                                fontFamily = InterFontFamily,
                                                fontSize = 14.5.sp,
                                                lineHeight = 20.sp
                                            ),
                                            color = if (isListening) colors.accent else colors.textSecondary.copy(alpha = 0.90f),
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
                                            fontFamily = InterFontFamily,
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp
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
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                if (voiceSearchEnabled) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                                onVoiceClick()
                                            }
                                            .testTag("voice_search_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    when {
                                                        isListening -> colors.error.copy(alpha = 0.16f)
                                                        colors.isDark -> Color(0xFF283552)
                                                        else -> Color.White.copy(alpha = 0.85f)
                                                    }
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (isListening) colors.error.copy(alpha = 0.45f)
                                                    else colors.border.copy(alpha = 0.65f),
                                                    shape = RoundedCornerShape(12.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                                                contentDescription = if (isListening) "Stop voice search" else "Voice search",
                                                tint = if (isListening) colors.error else colors.textPrimary,
                                                modifier = Modifier.size(20.dp)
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
                                    .padding(top = 10.dp),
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

                        // Full-width 56.dp pill gradient "Find glass" button
                        PremiumPrimaryButton(
                            text = "Find glass",
                            leadingIcon = Icons.Default.Search,
                            onClick = {
                                focusManager.clearFocus()
                                onSearch()
                            },
                            height = 56.dp,
                            cornerRadius = 28.dp,
                            modifier = Modifier.testTag("search_button")
                        )
                    }

                    if (didYouMeanSuggestions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        NeoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("did_you_mean_card"),
                            cornerRadius = 18.dp,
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
                                itemsIndexed(
                                    items = didYouMeanSuggestions,
                                    key = { index, suggestion -> "${index}_$suggestion" },
                                    contentType = { _, _ -> "did_you_mean_chip" }
                                ) { _, suggestion ->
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
                                .padding(top = 20.dp)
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
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (colors.isDark) Color(0xFFA8B5CC) else colors.textSecondary
                                )

                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onClearAllRecentSearches()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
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
                                        color = colors.secondaryCard,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 42.dp)
                                            .testTag("recent_search_chip_$index")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = 12.dp,
                                                vertical = 8.dp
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

            // 2. PHONE UPDATES PANEL: Launches | Deals | By price switch + full-width list rows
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
                        onLaunchPhoneClick = onLatestLaunchPhoneClick?.let { callback ->
                            { phone ->
                                focusManager.clearFocus()
                                callback(phone)
                            }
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
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            }

            // 3. Quiet brand footer
            item(key = "home_footer", contentType = "footer") {
                Text(
                    text = "Developed by Mohammed Aakif",
                    style = NeoTextStyles.Subtitle.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = colors.textSecondary.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 22.dp, bottom = 6.dp)
                        .testTag("home_footer_brand")
                )
            }
        }
    }
}
