package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.delay

/**
 * Checks connectivity and emits live internet status.
 */
@Composable
fun checkConnectionState(): State<Boolean> {
    val context = LocalContext.current
    val isConnected = remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (connectivityManager != null) {
            try {
                val activeNetwork = connectivityManager.activeNetwork
                val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
                isConnected.value = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            } catch (_: Exception) {}

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isConnected.value = true
                }
                override fun onLost(network: Network) {
                    isConnected.value = false
                }
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            try {
                connectivityManager.registerNetworkCallback(request, callback)
            } catch (_: Exception) {}
            onDispose {
                try {
                    connectivityManager.unregisterNetworkCallback(callback)
                } catch (_: Exception) {}
            }
        } else {
            onDispose {}
        }
    }
    return isConnected
}

/**
 * Clean Material 3 status banner when offline and cached data exists.
 */
@Composable
fun OfflineBanner(visible: Boolean? = null) {
    val liveConnected by checkConnectionState()
    val isShowing = visible ?: !liveConnected
    val colors = NeoTheme.colors

    AnimatedVisibility(
        visible = isShowing,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.error)
                    .statusBarsPadding()
                    .padding(vertical = 8.dp, horizontal = NeoDimens.ScreenPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = "Offline mode",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Offline — showing saved catalog data",
                    style = NeoTextStyles.StickerLabel,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            }
            NeoDivider()
        }
    }
}

/**
 * Full-screen Material 3 empty-network state when offline and no cached data exists.
 */
@Composable
fun NoInternetFullScreen(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(NeoDimens.ScreenPadding),
        contentAlignment = Alignment.Center
    ) {
        NeoCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            cornerRadius = NeoDimens.CardRadius,
            backgroundColor = colors.card,
            contentPadding = PaddingValues(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NeoStickerLabel(
                    text = "Offline",
                    backgroundColor = colors.error,
                    textColor = Color.White
                )

                Spacer(modifier = Modifier.height(16.dp))

                NeoLeadingIconSquare(
                    icon = Icons.Default.WifiOff,
                    contentDescription = "No internet connection",
                    size = 64.dp,
                    iconSize = 30.dp,
                    tintColor = colors.secondaryCard,
                    iconColor = colors.textPrimary
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "No Internet Connection",
                    style = NeoTextStyles.ScreenTitle.copy(fontSize = 20.sp),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Check your network connection and try again to load screen guard compatibility data.",
                    style = NeoTextStyles.Body,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                NeoPrimaryButton(
                    text = "Retry Connection",
                    leadingIcon = Icons.Default.Refresh,
                    showChevron = true,
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Clean Material 3 card shown when carrier/network IP blocking or timeout occurs.
 */
@Composable
fun AirplaneModeAlertCard(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        cornerRadius = NeoDimens.CardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(18.dp)
    ) {
        NeoStickerLabel(
            text = "IP Reset Recommended",
            backgroundColor = AccentAmber.copy(alpha = 0.16f),
            textColor = AccentAmber,
            icon = Icons.Default.AirplanemodeActive
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NeoLeadingIconSquare(
                icon = Icons.Default.AirplanemodeActive,
                contentDescription = "Airplane Mode Suggestion",
                size = 44.dp,
                iconSize = 22.dp,
                tintColor = AccentAmber.copy(alpha = 0.16f),
                iconColor = AccentAmber
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Connection or IP Timeout",
                    style = NeoTextStyles.CardTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = "Server blocked or timed out",
                    style = NeoTextStyles.Subtitle,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Toggle Airplane Mode ON for 5 seconds, then OFF to refresh your mobile IP address, then tap Retry.",
            style = NeoTextStyles.Body,
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoSecondaryButton(
                text = "Airplane",
                leadingIcon = Icons.Default.AirplanemodeActive,
                onClick = {
                    try {
                        context.startActivity(Intent(android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS))
                    } catch (_: Exception) {
                        try {
                            context.startActivity(Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS))
                        } catch (_: Exception) {
                            context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                        }
                    }
                },
                backgroundColor = colors.secondaryCard,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
            )

            NeoPrimaryButton(
                text = "Retry",
                leadingIcon = Icons.Default.Refresh,
                onClick = onRetry,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
            )
        }
    }
}

/**
 * Robust WhatsApp sharing with fallback to system share sheet.
 */
fun shareToWhatsApp(context: Context, text: String) {
    val whatsappIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        setPackage("com.whatsapp")
    }
    try {
        context.startActivity(whatsappIntent)
    } catch (_: Exception) {
        val w4bIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            setPackage("com.whatsapp.w4b")
        }
        try {
            context.startActivity(w4bIntent)
        } catch (_: Exception) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Compatibility"))
        }
    }
}

data class CardShareData(
    val productName: String,
    val modelCode: String? = null,
    val category: String? = null,
    val compatibleModels: List<String>
)

fun formatSingleCardText(
    productName: String,
    modelCode: String? = null,
    category: String? = null,
    compatibleModels: List<String>,
    includeDetails: Boolean = false
): String {
    val modelsStr = compatibleModels.joinToString(", ")
    return if (!includeDetails) {
        "Compatible: $modelsStr"
    } else {
        buildString {
            if (productName.isNotBlank()) append(productName)
            if (!modelCode.isNullOrBlank() && modelCode != productName) append(" ($modelCode)")
            if (!category.isNullOrBlank()) append("\nCategory: ").append(category)
            if (compatibleModels.isNotEmpty()) append("\nCompatible: ").append(modelsStr)
        }
    }
}

fun formatShareAllResultsText(
    cards: List<CardShareData>,
    includeDetails: Boolean = false,
    separatorStyle: String = "blank"
): String {
    val formattedCards = cards.mapIndexed { index, card ->
        val text = formatSingleCardText(
            productName = card.productName,
            modelCode = card.modelCode,
            category = card.category,
            compatibleModels = card.compatibleModels,
            includeDetails = includeDetails
        )
        if (separatorStyle == "numbered") {
            "${index + 1}. $text"
        } else {
            text
        }
    }
    val sep = when (separatorStyle) {
        "line" -> "\n----------\n"
        "numbered" -> "\n\n"
        else -> "\n\n"
    }
    return formattedCards.joinToString(sep)
}

fun executeAppShare(
    context: Context,
    text: String,
    shareMethod: String = "whatsapp"
) {
    if (shareMethod == "system") {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Compatibility"))
    } else {
        shareToWhatsApp(context, text)
    }
}

fun formatWhatsAppProductMessage(
    searchedModel: String,
    productName: String,
    category: String?,
    compatibleModels: List<String>
): String {
    return formatSingleCardText(productName, null, category, compatibleModels, includeDetails = false)
}

fun formatWhatsAppAllResultsMessage(
    searchedModel: String,
    items: List<Pair<String, String?>>
): String {
    val cards = items.map { (name, cat) ->
        CardShareData(productName = name, category = cat, compatibleModels = listOf(name))
    }
    return formatShareAllResultsText(cards, includeDetails = false, separatorStyle = "blank")
}

@Composable
fun ShareAllResultsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NeoPrimaryButton(
        text = "Share All Results",
        leadingIcon = Icons.Default.Share,
        showChevron = true,
        onClick = onClick,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun Modifier.appCardStyle(
    modifier: Modifier = Modifier,
    customShape: RoundedCornerShape? = null
): Modifier {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val radiusDp = uiConfig.cornerRadiusDp.coerceIn(8, 24).dp
    val shape = customShape ?: RoundedCornerShape(radiusDp)

    return this
        .clip(shape)
        .background(colors.card)
        .border(1.dp, colors.border, shape)
}

/**
 * Clean Material 3 Search Pill with Clear, Inline Scan, Voice Mic, and GO action pill,
 * plus optional Paste-from-Clipboard and Cross-Tab Switch chips.
 */
@Composable
fun PillSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    placeholderText: String = "Search model, e.g. V70Elite",
    recentSearches: List<RecentSearch> = emptyList(),
    onRecentSearchClick: (String) -> Unit = {},
    onDeleteRecentSearch: (String) -> Unit = {},
    voiceSearchEnabled: Boolean = true,
    isListening: Boolean = false,
    partialVoiceText: String = "",
    onVoiceClick: () -> Unit = {},
    didYouMeanSuggestions: List<String> = emptyList(),
    onSuggestionClick: (String) -> Unit = {},
    onDismissSuggestions: () -> Unit = {},
    onScanClick: (() -> Unit)? = null,
    clipboardHint: String? = null,
    onPasteClipboardClick: (() -> Unit)? = null,
    onSyncToOtherTabClick: (() -> Unit)? = null,
    otherTabLabel: String = "",
    crossTabJumps: List<Pair<String, () -> Unit>> = emptyList(),
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    var isFocused by remember { mutableStateOf(false) }

    val popularSuggestions = remember {
        listOf("V70Elite", "X300 Pro", "V40 Pro", "Reno 12", "GT 6", "S24 Ultra", "Note 13", "Y200", "F27 Pro")
    }

    val filteredSuggestions = remember(query) {
        if (query.trim().isEmpty() || query.length > 8) emptyList()
        else popularSuggestions.filter { it.contains(query.trim(), ignoreCase = true) }
    }

    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = query, selection = TextRange(query.length)))
    }

    LaunchedEffect(query) {
        if (query != textFieldValue.text) {
            textFieldValue = TextFieldValue(text = query, selection = TextRange(query.length))
        }
    }

    val isActive = isFocused || query.isNotEmpty()
    val searchShape = RoundedCornerShape(16.dp)
    val searchBorderColor = when {
        isListening -> colors.error
        isActive -> colors.accent
        else -> colors.border
    }
    val borderStrokeWidth = if (isActive || isListening) 1.5.dp else 1.dp
    val searchIconTint = when {
        isListening -> colors.error
        isActive -> colors.accent
        else -> colors.textSecondary
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = searchShape,
            color = colors.card,
            border = BorderStroke(borderStrokeWidth, searchBorderColor),
            shadowElevation = if (isFocused && !colors.isAmoled) 2.dp else 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Search,
                    contentDescription = if (isListening) "Listening" else "Search",
                    tint = searchIconTint,
                    modifier = Modifier.size(20.dp)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (textFieldValue.text.isEmpty()) {
                        Text(
                            text = if (isListening) "Listening in voice sheet…" else placeholderText,
                            style = NeoTextStyles.Body.copy(fontSize = 14.sp),
                            color = if (isListening) colors.accent else colors.textSecondary.copy(alpha = 0.8f),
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
                            fontSize = 15.sp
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
                            .size(38.dp)
                            .testTag("clear_search_query")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (onScanClick != null && query.isEmpty()) {
                    IconButton(
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onScanClick()
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("inline_scan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "Scan IMEI or model",
                            tint = colors.textPrimary,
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
                            .size(38.dp)
                            .testTag("voice_search_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                            contentDescription = if (isListening) "Stop voice search" else "Voice search",
                            tint = if (isListening) colors.error else colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Surface(
                    onClick = {
                        focusManager.clearFocus()
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onSearch()
                    },
                    shape = RoundedCornerShape(11.dp),
                    color = colors.accent,
                    contentColor = colors.onAccent,
                    modifier = Modifier
                        .height(40.dp)
                        .defaultMinSize(minWidth = 52.dp)
                        .testTag("search_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Go",
                            style = NeoTextStyles.Button.copy(fontSize = 14.sp),
                            color = colors.onAccent
                        )
                    }
                }
            }
        }

        val showClipboardPaste = !clipboardHint.isNullOrBlank() && onPasteClipboardClick != null &&
            !clipboardHint.equals(query.trim(), ignoreCase = true) && !isListening
        val effectiveJumps = remember(query, crossTabJumps, otherTabLabel, onSyncToOtherTabClick) {
            when {
                query.isBlank() -> emptyList()
                crossTabJumps.isNotEmpty() -> crossTabJumps
                onSyncToOtherTabClick != null && otherTabLabel.isNotBlank() ->
                    listOf("Check in $otherTabLabel" to onSyncToOtherTabClick)
                else -> emptyList()
            }
        }

        if (showClipboardPaste || effectiveJumps.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showClipboardPaste) {
                    item(key = "paste_clipboard_chip", contentType = "action_chip") {
                        NeoDashedChip(
                            label = "Paste: ${clipboardHint!!.take(18)}",
                            onClick = {
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                onPasteClipboardClick?.invoke()
                            },
                            modifier = Modifier.testTag("paste_clipboard_chip"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                items(
                    items = effectiveJumps,
                    key = { it.first },
                    contentType = { "cross_tab_chip" }
                ) { (chipLabel, onJump) ->
                    val isAiJump = chipLabel.contains("AI", ignoreCase = true)
                    NeoChip(
                        label = chipLabel,
                        selected = false,
                        leadingIcon = if (isAiJump) Icons.Default.AutoAwesome else Icons.Default.SwapHoriz,
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onJump()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag(
                            "jump_chip_${chipLabel.lowercase().replace(' ', '_')}"
                        )
                    )
                }
            }
        }

        if (didYouMeanSuggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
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
                        onClick = onDismissSuggestions,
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
                                onSuggestionClick(suggestion)
                            }
                        )
                    }
                }
            }
        }

        if (filteredSuggestions.isNotEmpty() && isFocused) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    items = filteredSuggestions,
                    key = { it },
                    contentType = { "popular_suggestion_chip" }
                ) { suggestion ->
                    NeoChip(
                        label = suggestion,
                        selected = false,
                        leadingIcon = Icons.Default.NorthWest,
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                            onQueryChange(suggestion)
                            focusManager.clearFocus()
                            onSearch()
                        }
                    )
                }
            }
        }

        if (recentSearches.isNotEmpty() && query.isEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            RecentSearchesRow(
                searches = recentSearches,
                onSearchClick = { q ->
                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                    onRecentSearchClick(q)
                },
                onDeleteClick = { q ->
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onDeleteRecentSearch(q)
                }
            )
        }
    }
}

/**
 * Category Chip Row with Parent and Subcategory hierarchy in clean Material 3 filter chips.
 */
@Composable
fun CategoryChipRow(
    categories: List<CategoryItem>,
    selectedCategoryId: String,
    onCategorySelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val uiConfig = NeoTheme.uiConfig

    val parents = remember(categories) {
        categories.filter { it.parentTitle == null }
    }

    val selectedCategory = remember(categories, selectedCategoryId) {
        categories.find { it.id == selectedCategoryId }
    }

    val activeParentTitle = remember(selectedCategoryId, selectedCategory) {
        when {
            selectedCategoryId.isEmpty() -> null
            selectedCategory != null -> selectedCategory.parentTitle ?: selectedCategory.title
            else -> null
        }
    }

    val activeParentItem = remember(parents, activeParentTitle) {
        if (activeParentTitle != null) {
            parents.find { it.title == activeParentTitle }
        } else null
    }

    val subcategories = remember(categories, activeParentItem) {
        if (activeParentItem == null) emptyList()
        else categories.filter { it.parentTitle == activeParentItem.title }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            item(key = "all_brands", contentType = "brand_chip") {
                NeoChip(
                    label = "All Brands",
                    selected = selectedCategoryId.isEmpty(),
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onCategorySelected("")
                    }
                )
            }

            items(
                items = parents,
                key = { it.id },
                contentType = { "brand_chip" }
            ) { parent ->
                NeoChip(
                    label = parent.title,
                    selected = activeParentTitle == parent.title,
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onCategorySelected(parent.id)
                    }
                )
            }
        }

        if (subcategories.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 2.dp)
            ) {
                items(
                    items = subcategories,
                    key = { it.id },
                    contentType = { "sub_brand_chip" }
                ) { subcat ->
                    NeoChip(
                        label = subcat.title,
                        selected = selectedCategoryId == subcat.id,
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onCategorySelected(subcat.id)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * Product Card for Meibo server in Material 3 Executive style:
 * Supports LIST, COMPACT, and 2-Column GRID view modes, Pin/Bookmark toggle,
 * clickable lightbox thumbnail, and Copy / WhatsApp / Share actions.
 */
@Composable
fun ProductCard(
    product: ProductItem,
    searchHighlight: String,
    includeDetails: Boolean = false,
    shareMethod: String = "whatsapp",
    onCopyClick: (String) -> Unit,
    onShareClick: (ProductItem) -> Unit,
    onModelSearch: (String) -> Unit = {},
    isPinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
    onImageClick: ((String, String, String) -> Unit)? = null,
    layoutMode: CatalogLayoutMode = LocalAppUiConfig.current.catalogLayoutMode,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val uiConfig = NeoTheme.uiConfig
    val colors = NeoTheme.colors
    val isCompactLayout = uiConfig.isCompact || layoutMode == CatalogLayoutMode.COMPACT
    val pad = when (layoutMode) {
        CatalogLayoutMode.GRID_2_COL -> 12.dp
        CatalogLayoutMode.COMPACT -> 14.dp
        CatalogLayoutMode.LIST -> 16.dp
    }
    val cardRadius = uiConfig.cornerRadiusDp.coerceIn(12, 24).dp

    val cardFormattedText = remember(product, includeDetails) {
        formatSingleCardText(
            productName = product.title,
            modelCode = product.title,
            category = product.categoryTitle.ifEmpty { null },
            compatibleModels = product.mobiles,
            includeDetails = includeDetails
        )
    }

    val subtitleText = remember(product) {
        buildString {
            if (product.goodsNo.isNotBlank()) append(product.goodsNo.uppercase()) else append("Meibo")
            if (product.stock > 0) append(" · Stock ${product.stock}")
        }
    }

    if (layoutMode == CatalogLayoutMode.GRID_2_COL) {
        NeoCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("product_card_${product.id}"),
            cornerRadius = cardRadius,
            backgroundColor = colors.card,
            borderColor = colors.border,
            borderWidth = 1.dp,
            contentPadding = PaddingValues(12.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                ItemImage(
                    imageUrl = product.imageUrl,
                    sizeDp = 96.dp,
                    onClick = if (product.imageUrl.isNotEmpty() && onImageClick != null) {
                        { onImageClick(product.imageUrl, product.title, subtitleText) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                )
                if (onTogglePin != null) {
                    NeoIconButton(
                        icon = if (isPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (isPinned) "Unpin" else "Pin",
                        onClick = onTogglePin,
                        size = 30.dp,
                        iconSize = 15.dp,
                        backgroundColor = if (isPinned) colors.accent else colors.card,
                        iconTint = if (isPinned) colors.onAccent else colors.textPrimary,
                        cornerRadius = 8.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = product.title,
                style = NeoTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${product.mobiles.size} compatible · ${product.categoryTitle.ifEmpty { "Guard" }}",
                style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))
            DeviceChips(
                devices = product.mobiles.take(3),
                searchHighlight = searchHighlight,
                highlightColor = colors.accent,
                compact = true,
                gridPreview = true,
                onModelClick = { model ->
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onCopyClick(model)
                }
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NeoCardActionButton(
                    label = "Copy",
                    icon = Icons.Default.ContentCopy,
                    backgroundColor = colors.secondaryCard,
                    contentColor = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onCopyClick(cardFormattedText)
                    }
                )
                NeoCardActionButton(
                    label = "",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    backgroundColor = WhatsAppGreen,
                    contentColor = Color.White,
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        shareToWhatsApp(context, cardFormattedText)
                        onShareClick(product)
                    }
                )
            }
        }
        return
    }

    val thumbSize = if (isCompactLayout) 52.dp else 62.dp
    val compatibleCountLabel = if (product.mobiles.size == 1) {
        "1 COMPATIBLE MODEL"
    } else {
        "${product.mobiles.size} COMPATIBLE MODELS"
    }

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("product_card_${product.id}"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        borderColor = colors.border,
        borderWidth = 1.dp,
        contentPadding = PaddingValues(pad)
    ) {
        // Sleek Top Micro-Header Row: Tonal Count & Category Badge + Compact 1-Tap Copy / WA / Share / Pin
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.accentContainer,
                    contentColor = colors.onAccentContainer
                ) {
                    Text(
                        text = compatibleCountLabel,
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = colors.onAccentContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (product.categoryTitle.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.secondaryCard,
                        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = product.categoryTitle,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onTogglePin != null) {
                    NeoIconButton(
                        icon = if (isPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (isPinned) "Remove pin" else "Pin glass",
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onTogglePin()
                        },
                        size = 34.dp,
                        iconSize = 16.dp,
                        backgroundColor = if (isPinned) colors.accent else colors.secondaryCard,
                        iconTint = if (isPinned) colors.onAccent else colors.textPrimary,
                        cornerRadius = 9.dp
                    )
                }
                NeoIconButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "Copy all compatible models",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onCopyClick(cardFormattedText)
                    },
                    size = 34.dp,
                    iconSize = 16.dp,
                    backgroundColor = colors.secondaryCard,
                    iconTint = colors.textPrimary,
                    cornerRadius = 9.dp
                )
                NeoIconButton(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Share via WhatsApp",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        shareToWhatsApp(context, cardFormattedText)
                        onShareClick(product)
                    },
                    size = 34.dp,
                    iconSize = 16.dp,
                    backgroundColor = WhatsAppGreen,
                    iconTint = Color.White,
                    cornerRadius = 9.dp
                )
                NeoIconButton(
                    icon = Icons.Default.Share,
                    contentDescription = "Share compatibility list",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        executeAppShare(context, cardFormattedText, shareMethod)
                        onShareClick(product)
                    },
                    size = 34.dp,
                    iconSize = 16.dp,
                    backgroundColor = colors.accent,
                    iconTint = colors.onAccent,
                    cornerRadius = 9.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Product Thumbnail + Title + Goods Code Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItemImage(
                imageUrl = product.imageUrl,
                sizeDp = thumbSize,
                onClick = if (product.imageUrl.isNotEmpty() && onImageClick != null) {
                    { onImageClick(product.imageUrl, product.title, subtitleText) }
                } else null,
                modifier = Modifier
                    .size(thumbSize)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = product.title,
                    style = NeoTextStyles.CardTitle.copy(
                        fontSize = if (isCompactLayout) 15.5.sp else 17.sp,
                        lineHeight = if (isCompactLayout) 20.sp else 22.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = subtitleText,
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.divider)
        Spacer(modifier = Modifier.height(14.dp))

        DeviceChips(
            devices = product.mobiles,
            searchHighlight = searchHighlight,
            highlightColor = colors.accent,
            compact = isCompactLayout,
            onModelClick = { model ->
                performConfiguredHaptic(view, uiConfig.hapticStrength)
                onCopyClick(model)
            }
        )
    }
}

/**
 * Product Card for NE-Minute server in Material 3 Executive style.
 */
@Composable
fun NEMinuteProductCard(
    item: NEMinuteItem,
    searchHighlight: String,
    includeDetails: Boolean = false,
    shareMethod: String = "whatsapp",
    onCopyClick: (String) -> Unit,
    onShareClick: (NEMinuteItem) -> Unit,
    onModelSearch: (String) -> Unit = {},
    isPinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
    onImageClick: ((String, String, String) -> Unit)? = null,
    layoutMode: CatalogLayoutMode = LocalAppUiConfig.current.catalogLayoutMode,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val uiConfig = NeoTheme.uiConfig
    val colors = NeoTheme.colors
    val isCompactLayout = uiConfig.isCompact || layoutMode == CatalogLayoutMode.COMPACT
    val pad = when (layoutMode) {
        CatalogLayoutMode.GRID_2_COL -> 12.dp
        CatalogLayoutMode.COMPACT -> 14.dp
        CatalogLayoutMode.LIST -> 16.dp
    }
    val cardRadius = uiConfig.cornerRadiusDp.coerceIn(12, 24).dp

    val allList = remember(item) {
        if (item.deviceGroups.isNotEmpty()) item.deviceGroups.flatMap { it.devices } else item.compatibleDevices
    }
    val cardFormattedText = remember(item, allList, includeDetails) {
        formatSingleCardText(
            productName = "NE-Minute Temper",
            modelCode = item.title,
            category = item.type.ifEmpty { null },
            compatibleModels = allList,
            includeDetails = includeDetails
        )
    }

    if (layoutMode == CatalogLayoutMode.GRID_2_COL) {
        NeoCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("ne_minute_card_${item.title}"),
            cornerRadius = cardRadius,
            backgroundColor = colors.card,
            borderColor = colors.border,
            borderWidth = 1.dp,
            contentPadding = PaddingValues(12.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                ItemImage(
                    imageUrl = item.imageUrl,
                    sizeDp = 96.dp,
                    onClick = if (item.imageUrl.isNotEmpty() && onImageClick != null) {
                        { onImageClick(item.imageUrl, item.title, item.type.ifEmpty { "NE-Minute" }) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                )
                if (onTogglePin != null) {
                    NeoIconButton(
                        icon = if (isPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (isPinned) "Unpin" else "Pin",
                        onClick = onTogglePin,
                        size = 30.dp,
                        iconSize = 15.dp,
                        backgroundColor = if (isPinned) colors.accent else colors.card,
                        iconTint = if (isPinned) colors.onAccent else colors.textPrimary,
                        cornerRadius = 8.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.title,
                style = NeoTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${allList.size} compatible · ${item.type.ifEmpty { "Temper" }}",
                style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            DeviceChips(
                devices = allList.take(3),
                searchHighlight = searchHighlight,
                highlightColor = colors.accent,
                compact = true,
                gridPreview = true,
                onModelClick = { dev ->
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onCopyClick(dev)
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NeoCardActionButton(
                    label = "Copy",
                    icon = Icons.Default.ContentCopy,
                    backgroundColor = colors.secondaryCard,
                    contentColor = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onCopyClick(cardFormattedText)
                    }
                )
                NeoCardActionButton(
                    label = "",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    backgroundColor = WhatsAppGreen,
                    contentColor = Color.White,
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        shareToWhatsApp(context, cardFormattedText)
                        onShareClick(item)
                    }
                )
            }
        }
        return
    }

    val thumbSize = if (isCompactLayout) 52.dp else 62.dp
    val totalDevices = allList.size
    val compatibleCountLabel = if (totalDevices == 1) {
        "1 COMPATIBLE MODEL"
    } else {
        "$totalDevices COMPATIBLE MODELS"
    }

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ne_minute_card_${item.title}"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        borderColor = colors.border,
        borderWidth = 1.dp,
        contentPadding = PaddingValues(pad)
    ) {
        // Sleek Top Micro-Header Row: Tonal Count & Type Badge + Compact 1-Tap Copy / WA / Share / Pin
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.accentContainer,
                    contentColor = colors.onAccentContainer
                ) {
                    Text(
                        text = compatibleCountLabel,
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = colors.onAccentContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = item.type.ifEmpty { "Tempered Glass" },
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onTogglePin != null) {
                    NeoIconButton(
                        icon = if (isPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (isPinned) "Remove pin" else "Pin glass",
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onTogglePin()
                        },
                        size = 34.dp,
                        iconSize = 16.dp,
                        backgroundColor = if (isPinned) colors.accent else colors.secondaryCard,
                        iconTint = if (isPinned) colors.onAccent else colors.textPrimary,
                        cornerRadius = 9.dp
                    )
                }
                NeoIconButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "Copy all compatible models",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onCopyClick(cardFormattedText)
                    },
                    size = 34.dp,
                    iconSize = 16.dp,
                    backgroundColor = colors.secondaryCard,
                    iconTint = colors.textPrimary,
                    cornerRadius = 9.dp
                )
                NeoIconButton(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Share via WhatsApp",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        shareToWhatsApp(context, cardFormattedText)
                        onShareClick(item)
                    },
                    size = 34.dp,
                    iconSize = 16.dp,
                    backgroundColor = WhatsAppGreen,
                    iconTint = Color.White,
                    cornerRadius = 9.dp
                )
                NeoIconButton(
                    icon = Icons.Default.Share,
                    contentDescription = "Share compatibility list",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        executeAppShare(context, cardFormattedText, shareMethod)
                        onShareClick(item)
                    },
                    size = 34.dp,
                    iconSize = 16.dp,
                    backgroundColor = colors.accent,
                    iconTint = colors.onAccent,
                    cornerRadius = 9.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Thumbnail + Title + NE-Minute Source Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItemImage(
                imageUrl = item.imageUrl,
                sizeDp = thumbSize,
                onClick = if (item.imageUrl.isNotEmpty() && onImageClick != null) {
                    { onImageClick(item.imageUrl, item.title, item.type.ifEmpty { "NE-Minute" }) }
                } else null,
                modifier = Modifier
                    .size(thumbSize)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.title,
                    style = NeoTextStyles.CardTitle.copy(
                        fontSize = if (isCompactLayout) 15.5.sp else 17.sp,
                        lineHeight = if (isCompactLayout) 20.sp else 22.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "NE-Minute Catalog · ${item.type.ifEmpty { "Tempered Glass" }}",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.divider)
        Spacer(modifier = Modifier.height(14.dp))

        if (item.deviceGroups.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                item.deviceGroups.forEachIndexed { index, group ->
                    if (index > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.divider.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    val rawName = group.groupName.trim()
                    val labelText = if (rawName.contains("model code", ignoreCase = true)) rawName else "$rawName (Model Code)"
                    Text(
                        text = labelText,
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        ),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 9.dp)
                    )
                    DeviceChips(
                        devices = group.devices,
                        searchHighlight = searchHighlight,
                        highlightColor = colors.accent,
                        compact = isCompactLayout,
                        onModelClick = { dev ->
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onCopyClick(dev)
                        }
                    )
                }
            }
        } else {
            if (item.title.isNotBlank()) {
                Text(
                    text = "${item.title.trim()} (Model Code)",
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp
                    ),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 9.dp)
                )
            }
            DeviceChips(
                devices = item.compatibleDevices,
                searchHighlight = searchHighlight,
                highlightColor = colors.accent,
                compact = isCompactLayout,
                onModelClick = { dev ->
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onCopyClick(dev)
                }
            )
        }
    }
}

/**
 * Material 3 Skeleton Loader with GPU-cached tonal shimmer and segmented progress bar.
 */
@Composable
fun SkeletonLoadingList(modifier: Modifier = Modifier, count: Int = 4) {
    val colors = NeoTheme.colors
    val shimmerProgress = rememberNeoShimmerProgress()
    var activeStep by remember { mutableStateOf(1) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(280)
            activeStep = (activeStep % 5) + 1
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(NeoDimens.CardSpacing),
        contentPadding = PaddingValues(top = 6.dp, bottom = 80.dp)
    ) {
        item(key = "skeleton_progress_header", contentType = "skeleton_header") {
            NeoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NeoDimens.SecondaryCardRadius,
                backgroundColor = colors.secondaryCard,
                contentPadding = PaddingValues(14.dp)
            ) {
                Text(
                    text = "Loading compatibility data...",
                    style = NeoTextStyles.MonoSmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                NeoProgressSegments(totalSegments = 5, filledSegments = activeStep)
            }
        }

        items(
            count = count,
            key = { index -> "skeleton_card_$index" },
            contentType = { "skeleton_card" }
        ) {
            NeoSkeletonShimmerCard(shimmerProgress = shimmerProgress)
        }
    }
}

/**
 * Empty state card with clean Material 3 styling and search tips.
 */
@Composable
fun EmptyStateView(
    message: String = "No Results Found",
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        NeoCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = NeoDimens.CardRadius,
            backgroundColor = colors.card,
            contentPadding = PaddingValues(22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NeoStickerLabel(
                    text = "No matches",
                    backgroundColor = colors.secondaryCard,
                    textColor = colors.textPrimary
                )

                Spacer(modifier = Modifier.height(14.dp))

                NeoLeadingIconSquare(
                    icon = Icons.Default.SearchOff,
                    size = 56.dp,
                    iconSize = 26.dp,
                    tintColor = colors.accentContainer,
                    iconColor = colors.onAccentContainer
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = message,
                    style = NeoTextStyles.CardTitle,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Search tips",
                    style = NeoTextStyles.MonoSmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "• Try entering just the model number (e.g. \"V70\")\n• Remove \"Pro\" or \"5G\" for broader cross-matches\n• Check both Meibo and NE-Minute tabs below",
                    style = NeoTextStyles.Subtitle,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

/**
 * Recent searches row with clean tonal badge and chips.
 */
@Composable
fun RecentSearchesRow(
    searches: List<RecentSearch>,
    onSearchClick: (String) -> Unit,
    onDeleteClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (searches.isEmpty()) return
    val colors = NeoTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = "Recent searches",
            style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
            color = colors.textSecondary,
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(
                items = searches,
                key = { it.query },
                contentType = { "recent_search_chip" }
            ) { search ->
                NeoChip(
                    label = search.query,
                    selected = false,
                    onClick = { onSearchClick(search.query) },
                    trailingContent = {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryCard)
                                .clickable { onDeleteClick(search.query) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Delete",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    },
                    contentPadding = PaddingValues(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                )
            }
        }
    }
}

/**
 * Exact-sized product thumbnail loader respecting [ImageLoadMode].
 */
@Composable
fun ItemImage(
    imageUrl: String,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 64.dp,
    onClick: (() -> Unit)? = null
) {
    val colors = NeoTheme.colors
    val imageLoadMode = NeoTheme.uiConfig.imageLoadMode
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    if (imageUrl.isNotEmpty() && imageLoadMode != ImageLoadMode.TEXT_ONLY_TURBO) {
        var isError by remember(imageUrl) { mutableStateOf(false) }
        val context = LocalContext.current
        val density = LocalDensity.current
        val targetPx = remember(sizeDp, imageLoadMode, density) {
            val rawPx = with(density) { sizeDp.roundToPx() }.coerceIn(48, 256)
            when (imageLoadMode) {
                ImageLoadMode.FAST_LIGHT -> rawPx.coerceAtMost(144)
                ImageLoadMode.AUTO_HD -> rawPx.coerceAtMost(256)
                ImageLoadMode.TEXT_ONLY_TURBO -> 64
            }
        }

        val imageRequest = remember(imageUrl, targetPx, context) {
            ImageRequest.Builder(context)
                .data(imageUrl)
                .crossfade(false)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .size(targetPx, targetPx)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }

        if (!isError) {
            Box(modifier = modifier.then(clickMod)) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = "Product image",
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.secondaryCard),
                    contentScale = ContentScale.Crop,
                    onError = { isError = true }
                )
                if (onClick != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .size(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.card.copy(alpha = 0.88f))
                            .border(1.dp, colors.border, RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = "Zoom product image",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = modifier
                    .background(colors.secondaryCard)
                    .then(clickMod),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Image unavailable",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    } else {
        PlaceholderImage(modifier = modifier)
    }
}

@Composable
fun PlaceholderImage(modifier: Modifier = Modifier) {
    val colors = NeoTheme.colors
    Box(
        modifier = modifier.background(colors.secondaryCard),
        contentAlignment = Alignment.Center
    ) {
        NeoGlassFallbackIcon(modifier = Modifier.size(34.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceChips(
    devices: List<String>,
    searchHighlight: String,
    highlightColor: Color = NeoTheme.colors.accent,
    compact: Boolean = false,
    gridPreview: Boolean = false,
    onModelClick: (String) -> Unit = {}
) {
    var isExpanded by remember { mutableStateOf(false) }
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig

    // Partition matched (starred) models at top and remaining compatible models below
    val partitioned = remember(devices, searchHighlight) {
        val q = SmartQueryEngine.normalizeAlphanumeric(searchHighlight)
        if (q.isEmpty()) {
            emptyList<String>() to devices
        } else {
            val matched = ArrayList<Pair<String, Int>>()
            val others = ArrayList<String>()
            for (dev in devices) {
                val devClean = SmartQueryEngine.normalizeAlphanumeric(dev)
                val rank = when {
                    devClean == q -> 3
                    devClean.startsWith(q) -> 2
                    devClean.contains(q) -> 1
                    else -> 0
                }
                if (rank > 0) {
                    matched.add(dev to rank)
                } else {
                    others.add(dev)
                }
            }
            matched.sortByDescending { it.second }
            matched.map { it.first } to others
        }
    }

    val matchedDevices = partitioned.first
    val compatibleDevices = partitioned.second

    val compatibleLimit = when {
        gridPreview -> 3
        compact -> 8
        else -> 12
    }
    val hasMoreCompatible = !gridPreview && compatibleDevices.size > compatibleLimit
    val visibleCompatible = if (!isExpanded && hasMoreCompatible) {
        compatibleDevices.take(compatibleLimit)
    } else {
        compatibleDevices
    }

    val chipHSpacing = if (gridPreview) 6.dp else 8.dp
    val chipVSpacing = if (gridPreview) 6.dp else 9.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (!uiConfig.animationsDisabled) Modifier.animateContentSize() else Modifier)
    ) {
        // 1. Starred Matched Model Pills at the top
        if (matchedDevices.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(chipHSpacing),
                verticalArrangement = Arrangement.spacedBy(chipVSpacing)
            ) {
                matchedDevices.forEach { device ->
                    DeviceChipItem(
                        device = device,
                        isHighlighted = true,
                        highlightColor = highlightColor,
                        compact = compact,
                        gridPreview = gridPreview,
                        onClick = { onModelClick(device) }
                    )
                }
            }
        }

        // 2. Clean 1dp hairline divider separating matched pills from compatible chip cloud
        if (matchedDevices.isNotEmpty() && visibleCompatible.isNotEmpty()) {
            Spacer(modifier = Modifier.height(if (gridPreview) 7.dp else 11.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            Spacer(modifier = Modifier.height(if (gridPreview) 7.dp else 11.dp))
        }

        // 3. Wrapped FlowRow Chip Cloud of Compatible Models
        if (visibleCompatible.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(chipHSpacing),
                verticalArrangement = Arrangement.spacedBy(chipVSpacing)
            ) {
                visibleCompatible.forEach { device ->
                    DeviceChipItem(
                        device = device,
                        isHighlighted = false,
                        highlightColor = highlightColor,
                        compact = compact,
                        gridPreview = gridPreview,
                        onClick = { onModelClick(device) }
                    )
                }

                if (!isExpanded && hasMoreCompatible) {
                    val remaining = compatibleDevices.size - compatibleLimit
                    NeoDashedChip(
                        label = "+$remaining more",
                        onClick = { isExpanded = true },
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (hasMoreCompatible) {
            Spacer(modifier = Modifier.height(10.dp))
            NeoSecondaryButton(
                text = if (isExpanded) "Show Less" else "Show All (${devices.size})",
                leadingIcon = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                onClick = { isExpanded = !isExpanded },
                backgroundColor = colors.secondaryCard,
                cornerRadius = 12.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            )
        }
    }
}

/**
 * Refined Material 3 model chip with crisp Space Grotesk typography, high-contrast ink,
 * starred accent styling for matched models, and soft parenthetical tag formatting.
 */
@Composable
fun DeviceChipItem(
    device: String,
    isHighlighted: Boolean,
    highlightColor: Color,
    compact: Boolean = false,
    gridPreview: Boolean = false,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current

    val shape = RoundedCornerShape(10.dp)
    val bg = when {
        isHighlighted -> highlightColor
        colors.isDark -> colors.surfaceContainerHigh
        else -> colors.secondaryCard
    }
    val fg = if (isHighlighted) colors.onAccent else colors.textPrimary.copy(alpha = 0.96f)
    val secondaryFg = if (isHighlighted) colors.onAccent.copy(alpha = 0.84f) else colors.textSecondary
    val stroke = if (isHighlighted) {
        BorderStroke(1.dp, highlightColor.copy(alpha = 0.85f))
    } else {
        BorderStroke(1.dp, colors.border)
    }
    val elevation = if (isHighlighted && !colors.isAmoled) 2.dp else 0.dp

    val formattedLabel = remember(device, isHighlighted, fg, secondaryFg) {
        formatCompatibleModelLabel(
            text = device,
            primaryColor = fg,
            secondaryColor = secondaryFg,
            isHighlighted = isHighlighted
        )
    }

    val textSize = when {
        gridPreview -> 12.sp
        isHighlighted -> 14.sp
        compact -> 13.5.sp
        else -> 14.sp
    }
    val hPad = if (gridPreview) 10.dp else 14.dp
    val vPad = if (gridPreview) 6.dp else 9.dp
    val minHeight = if (gridPreview) 32.dp else 38.dp

    Surface(
        onClick = {
            performConfiguredHaptic(view, uiConfig.hapticStrength)
            onClick()
        },
        modifier = Modifier.defaultMinSize(minHeight = minHeight),
        shape = shape,
        color = bg,
        contentColor = fg,
        border = stroke,
        shadowElevation = elevation
    ) {
        Row(
            modifier = Modifier.padding(horizontal = hPad, vertical = vPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isHighlighted) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Matched model",
                    tint = fg,
                    modifier = Modifier.size(if (gridPreview) 13.dp else 15.dp)
                )
            }
            Text(
                text = formattedLabel,
                style = NeoTextStyles.Body.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = textSize,
                    lineHeight = (textSize.value + 4.5f).sp,
                    letterSpacing = if (isHighlighted) 0.2.sp else 0.15.sp,
                    fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = fg,
                softWrap = true,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Interactive Live Material 3 Theme & Surface Preview Card in Appearance Settings.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsPreviewCard(
    cardStyle: String,
    accentColor: String,
    cornerRadiusDp: Int,
    fontSize: String,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val radius = cornerRadiusDp.coerceIn(8, 24).dp
    var previewPinned by remember { mutableStateOf(true) }
    val themeName = AppThemeMode.fromKey(uiConfig.themeMode).label

    NeoCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = radius,
        backgroundColor = colors.secondaryCard,
        contentPadding = PaddingValues(if (isCompact) 14.dp else 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                NeoLeadingIconSquare(
                    icon = Icons.Default.Style,
                    size = if (isCompact) 38.dp else 42.dp,
                    iconSize = 20.dp
                )
                Column {
                    Text(
                        text = "V70 Elite 5D Glass",
                        style = NeoTextStyles.CardTitle.copy(fontSize = if (isCompact) 14.sp else 16.sp),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "$themeName · ${uiConfig.neoStylePreset.label}",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                        color = colors.textSecondary
                    )
                }
            }

            NeoIconButton(
                icon = if (previewPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                contentDescription = "Preview pin toggle",
                onClick = { previewPinned = !previewPinned },
                size = 34.dp,
                iconSize = 16.dp,
                backgroundColor = if (previewPinned) colors.accent else colors.card,
                iconTint = if (previewPinned) colors.onAccent else colors.textPrimary,
                cornerRadius = 10.dp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeviceChipItem(
                    device = "V70 Elite",
                    isHighlighted = true,
                    highlightColor = colors.accent,
                    compact = true,
                    onClick = {}
                )
                DeviceChipItem(
                    device = "V70 Pro",
                    isHighlighted = false,
                    highlightColor = colors.accent,
                    compact = true,
                    onClick = {}
                )
            }
            NeoStickerLabel(
                text = "${radius.value.toInt()}dp",
                backgroundColor = colors.accent,
                textColor = colors.onAccent
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        NeoProgressSegments(totalSegments = 4, filledSegments = 3, segmentHeight = 8.dp)
    }
}

// ================= BRAND LOGOS =================

@Composable
fun MeiboLogoIcon(modifier: Modifier = Modifier) {
    val colors = NeoTheme.colors
    Column(
        modifier = modifier.size(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "MB",
            style = NeoTextStyles.Button.copy(fontSize = 12.sp, letterSpacing = 0.5.sp),
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(3.dp)
                .background(colors.accent, shape = RoundedCornerShape(2.dp))
        )
    }
}

@Composable
fun MeiboFullBrandLogo(modifier: Modifier = Modifier) {
    val colors = NeoTheme.colors
    Column(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "MEIBO",
                style = NeoTextStyles.ScreenTitle.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                ),
                color = colors.textPrimary
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.accent)
            )
        }
        Text(
            text = "GLASS CATALOG",
            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, letterSpacing = 1.6.sp),
            color = colors.textSecondary
        )
    }
}

@Composable
fun NEMinuteLogoIcon(modifier: Modifier = Modifier) {
    val colors = NeoTheme.colors
    Box(
        modifier = modifier.size(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerX = w / 2f
            val centerY = h * 0.78f
            val radius = w * 0.42f

            drawArc(
                color = colors.border,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            val pointerLen = radius * 0.9f
            val needleRad = Math.toRadians(-45.0)
            val needleEndX = centerX + (pointerLen * Math.cos(needleRad)).toFloat()
            val needleEndY = centerY + (pointerLen * Math.sin(needleRad)).toFloat()
            drawLine(
                color = colors.accent,
                start = Offset(centerX, centerY),
                end = Offset(needleEndX, needleEndY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun NEMinuteFullBrandLogo(modifier: Modifier = Modifier) {
    val colors = NeoTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier.padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .padding(end = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val centerX = w * 0.5f
                val centerY = h * 0.78f
                val radius = w * 0.44f

                drawArc(
                    color = colors.border,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                val pointerLen = radius * 0.95f
                val needleRad = Math.toRadians(-40.0)
                val needleEndX = centerX + (pointerLen * Math.cos(needleRad)).toFloat()
                val needleEndY = centerY + (pointerLen * Math.sin(needleRad)).toFloat()

                drawLine(
                    color = colors.accent,
                    start = Offset(centerX, centerY),
                    end = Offset(needleEndX, needleEndY),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = colors.border,
                    radius = 2.5.dp.toPx(),
                    center = Offset(centerX, centerY)
                )
            }
        }

        Column(horizontalAlignment = Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "NE MIN",
                    style = NeoTextStyles.ScreenTitle.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic
                    ),
                    color = colors.textPrimary
                )

                Box(
                    modifier = Modifier
                        .size(width = 11.dp, height = 15.dp)
                        .padding(horizontal = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = Path().apply {
                            moveTo(size.width / 2f, 2.dp.toPx())
                            cubicTo(
                                size.width * 0.9f, size.height * 0.3f,
                                size.width * 0.85f, size.height * 0.85f,
                                size.width / 2f, size.height - 1.dp.toPx()
                            )
                            cubicTo(
                                size.width * 0.15f, size.height * 0.85f,
                                size.width * 0.1f, size.height * 0.3f,
                                size.width / 2f, 2.dp.toPx()
                            )
                        }
                        drawPath(path = path, color = colors.accent)
                    }
                }

                Text(
                    text = "TE",
                    style = NeoTextStyles.ScreenTitle.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic
                    ),
                    color = colors.textPrimary
                )
            }

            Box(
                modifier = Modifier
                    .width(88.dp)
                    .height(3.dp)
                    .background(colors.accent, shape = RoundedCornerShape(2.dp))
            )
        }
    }
}

/**
 * 3-slide Material 3 onboarding dialog with segmented progress bar.
 */
@Composable
fun FirstTimeTipsDialog(
    onDismiss: () -> Unit
) {
    var currentSlide by remember { mutableStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    val slides = remember {
        listOf(
            Triple(
                Icons.Default.Search,
                "Search any phone model",
                "Type the model name to find 100% compatible tempered glass."
            ),
            Triple(
                Icons.Default.SwapHoriz,
                "Switch catalogs",
                "Use the Meibo and NE-Minute tabs at the bottom to check both catalogs."
            ),
            Triple(
                Icons.Default.Share,
                "Copy & Share",
                "Tap Copy or WhatsApp on any result to share compatible models instantly."
            )
        )
    }

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = slides[currentSlide].second,
        badgeText = "Tip ${currentSlide + 1} of 3",
        icon = slides[currentSlide].first
    ) {
        Text(
            text = slides[currentSlide].third,
            style = NeoTextStyles.Body,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(18.dp))

        NeoProgressSegments(
            totalSegments = 3,
            filledSegments = currentSlide + 1,
            segmentHeight = 10.dp
        )

        Spacer(modifier = Modifier.height(20.dp))

        if (currentSlide < 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSecondaryButton(
                    text = "Skip",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier.weight(1f)
                )
                NeoPrimaryButton(
                    text = "Next",
                    showChevron = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentSlide++
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            NeoPrimaryButton(
                text = "Get Started",
                showChevron = true,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Compact Material 3 banner shown at the top of search results whenever SmartQueryEngine
 * matched via a fallback query or offers identical-screen twin phone aliases.
 */
@Composable
fun NeoFallbackMatchBanner(
    resolution: SearchResolutionInfo,
    onQueryChipClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val showFallback = !resolution.fallbackReason.isNullOrBlank()
    val altQueries = remember(resolution) {
        val currentMatchedLower = resolution.matchedQuery.trim().lowercase()
        val origLower = resolution.originalQuery.trim().lowercase()
        val seen = HashSet<String>()
        val list = ArrayList<String>()
        resolution.aliasSuggestions.forEach { alias ->
            val key = alias.trim().lowercase()
            if (key.isNotEmpty() && key != currentMatchedLower && key != origLower && seen.add(key)) {
                list.add(alias)
            }
        }
        resolution.triedQueries.forEach { tried ->
            val key = tried.trim().lowercase()
            if (key.isNotEmpty() && key != currentMatchedLower && key != origLower && seen.add(key) && list.size < 6) {
                list.add(tried)
            }
        }
        list
    }

    if (!showFallback && altQueries.isEmpty()) return

    val colors = NeoTheme.colors
    val haptic = LocalHapticFeedback.current
    val badgeColor = if (resolution.isLastResortTrim) AccentAmber.copy(alpha = 0.16f) else colors.accentContainer
    val badgeTextColor = if (resolution.isLastResortTrim) AccentAmber else colors.onAccentContainer
    val badgeLabel = if (resolution.isLastResortTrim) "Verify fit" else "Auto-matched"

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fallback_match_banner"),
        cornerRadius = 16.dp,
        backgroundColor = colors.secondaryCard,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoStickerLabel(
                text = badgeLabel,
                backgroundColor = badgeColor,
                textColor = badgeTextColor,
                icon = if (resolution.isLastResortTrim) Icons.Default.WarningAmber else Icons.Default.AutoAwesome
            )

            Column(modifier = Modifier.weight(1f)) {
                if (showFallback) {
                    Text(
                        text = "Matched: \"${resolution.matchedQuery}\"",
                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "(${resolution.fallbackReason})",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Twin screen aliases available",
                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Tap a twin model to cross-check more stock",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (altQueries.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (resolution.aliasSuggestions.isNotEmpty()) "Twin models & tried queries" else "Alternative queries",
                style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(
                    items = altQueries,
                    key = { it },
                    contentType = { "fallback_alt_chip" }
                ) { alt ->
                    NeoDashedChip(
                        label = alt,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onQueryChipClick(alt)
                        },
                        backgroundColor = colors.card,
                        modifier = Modifier.testTag("fallback_chip_${alt.lowercase().replace(" ", "_")}")
                    )
                }
            }
        }
    }
}
