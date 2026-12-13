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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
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
 * Clean number-lookup style Home Search Area for Glass Finder:
 * - Phone icon label ("Enter the phone model")
 * - Large 56dp input card with Clear + Voice Mic buttons (no inline Go button)
 * - Autocomplete suggestions list (unchanged)
 * - Full-width 52dp "Search" CTA button
 * - "Latest launches" (top 10 phones in a compact 2-column grid with photo, name & date, hidden when empty)
 * - "Recent searches" (last 6 searches vertical list with Clear option, hidden when empty)
 *
 * Scrolls smoothly on small screens and respects system navigation bar + IME insets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeLookupSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    placeholderText: String = "e.g. Samsung A54, Vivo T5, Moto G34",
    voiceSearchEnabled: Boolean = true,
    isListening: Boolean = false,
    partialVoiceText: String = "",
    onVoiceClick: () -> Unit = {},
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
    latestLaunches: List<LatestLaunchPhone> = emptyList(),
    onLatestLaunchClick: (String) -> Unit = {},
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
    val visibleLaunches = remember(latestLaunches) { latestLaunches.take(10) }
    val launchRows = remember(visibleLaunches) { visibleLaunches.chunked(2) }
    val visibleRecents = remember(recentSearches) { recentSearches.take(6) }

    val isActive = isFocused || query.isNotEmpty()
    val inputShape = RoundedCornerShape(16.dp)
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
                top = 18.dp,
                bottom = navBarBottomPadding + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // 1. Lookup Label + Large 56dp Input Card + Suggestions + Full-width 52dp Search Button
            item(key = "home_lookup_form", contentType = "lookup_form") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_search_label_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Smartphone,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Enter the phone model",
                            style = NeoTextStyles.RowTitle.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("home_search_label")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Large 56dp input card with Clear + Voice Mic (no inline Go button)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("home_search_input_card"),
                        shape = inputShape,
                        color = colors.card,
                        border = BorderStroke(borderWidth, borderColor),
                        shadowElevation = if (isFocused && !colors.isAmoled) 2.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 16.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Search,
                                contentDescription = if (isListening) "Listening" else "Phone model search",
                                tint = leadingIconTint,
                                modifier = Modifier.size(20.dp)
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (textFieldValue.text.isEmpty()) {
                                    Text(
                                        text = if (isListening) {
                                            partialVoiceText.ifBlank { "Listening…" }
                                        } else {
                                            placeholderText
                                        },
                                        style = NeoTextStyles.Body.copy(fontSize = 15.sp),
                                        color = if (isListening) colors.accent else colors.textSecondary.copy(alpha = 0.78f),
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
                                        fontSize = 16.sp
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
                                        .size(44.dp)
                                        .testTag("clear_search_query")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            if (voiceSearchEnabled) {
                                IconButton(
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                        onVoiceClick()
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("voice_search_button")
                                ) {
                                    Icon(
                                        imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                                        contentDescription = if (isListening) "Stop voice search" else "Voice search",
                                        tint = if (isListening) colors.error else colors.textPrimary,
                                        modifier = Modifier.size(21.dp)
                                    )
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

                    Spacer(modifier = Modifier.height(12.dp))

                    // Full-width 52dp Search CTA button
                    Surface(
                        onClick = {
                            focusManager.clearFocus()
                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                            onSearch()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.accent,
                        contentColor = colors.onAccent,
                        shadowElevation = if (colors.isAmoled) 0.dp else 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("search_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Search",
                                style = NeoTextStyles.Button.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.2.sp
                                ),
                                color = colors.onAccent,
                                maxLines = 1
                            )
                        }
                    }

                    if (didYouMeanSuggestions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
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
                }
            }

            // 2. Latest launches (top 10 models in a compact 2-column grid; hidden if none saved)
            if (visibleLaunches.isNotEmpty()) {
                item(key = "home_latest_launches", contentType = "latest_launches") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 22.dp)
                            .testTag("latest_launches_section")
                    ) {
                        Text(
                            text = "Latest launches",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp
                            ),
                            color = colors.textSecondary
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("latest_launches_grid"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            launchRows.forEachIndexed { rowIndex, rowPhones ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowPhones.forEachIndexed { colIndex, phone ->
                                        val globalIndex = rowIndex * 2 + colIndex
                                        LatestLaunchGridCard(
                                            index = globalIndex,
                                            phone = phone,
                                            onClick = {
                                                focusManager.clearFocus()
                                                performConfiguredHaptic(
                                                    view,
                                                    uiConfig.hapticStrength,
                                                    isPrimaryAction = true
                                                )
                                                onLatestLaunchClick(phone.modelName)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (rowPhones.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Recent searches (last 6 searches as a vertical list with Clear; hidden when empty)
            if (visibleRecents.isNotEmpty()) {
                item(key = "home_recent_searches", contentType = "recent_searches") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 22.dp)
                            .testTag("recent_searches_section")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recent searches",
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.4.sp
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
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("clear_recent_searches_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Clear",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.accent
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recent_searches_card"),
                            shape = RoundedCornerShape(16.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                visibleRecents.forEachIndexed { index, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                focusManager.clearFocus()
                                                performConfiguredHaptic(
                                                    view,
                                                    uiConfig.hapticStrength,
                                                    isPrimaryAction = true
                                                )
                                                onRecentSearchClick(item.query)
                                            }
                                            .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                                            .testTag("recent_search_row_$index"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.History,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Text(
                                            text = item.query,
                                            style = NeoTextStyles.Body.copy(
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )

                                        IconButton(
                                            onClick = {
                                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                onDeleteRecentSearch(item.query)
                                            },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("delete_recent_search_$index")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove ${item.query}",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    if (index < visibleRecents.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.6.dp,
                                            color = colors.border.copy(alpha = 0.55f),
                                            modifier = Modifier.padding(horizontal = 14.dp)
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
}

@Composable
internal fun LatestLaunchGridCard(
    index: Int,
    phone: LatestLaunchPhone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val imageUrl = phone.imageUrl.trim()
    val imageRequest = remember(imageUrl, context) {
        if (imageUrl.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(imageUrl)
                .addHeader("User-Agent", LatestLaunchesRepository.MOBILE_USER_AGENT)
                .crossfade(200)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        } else {
            null
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .heightIn(min = 60.dp)
            .testTag("latest_launch_chip_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (imageRequest != null) Color.White else colors.secondaryCard,
                border = BorderStroke(0.6.dp, colors.border.copy(alpha = 0.7f)),
                modifier = Modifier
                    .size(40.dp)
                    .testTag("latest_launch_photo_$index")
            ) {
                if (imageRequest != null) {
                    SubcomposeAsyncImage(
                        model = imageRequest,
                        contentDescription = phone.modelName,
                        contentScale = ContentScale.Fit,
                        loading = {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Smartphone,
                                    contentDescription = null,
                                    tint = colors.textSecondary.copy(alpha = 0.55f),
                                    modifier = Modifier.size(18.dp)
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
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(2.dp)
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
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = phone.modelName,
                    style = NeoTextStyles.Body.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = phone.launchDateDisplay,
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
