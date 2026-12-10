package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
 * Flat Neo-Brutalist banner when offline and cached data exists.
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
                    contentDescription = "Offline Mode",
                    tint = NeoInkDark,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "OFFLINE — SHOWING SAVED DATA",
                    style = NeoTextStyles.StickerLabel,
                    color = NeoInkDark,
                    textAlign = TextAlign.Center
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(NeoDimens.BorderWidth)
                    .background(colors.border)
            )
        }
    }
}

/**
 * Full-screen Neo-Brutalist message when offline and no cached data exists.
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
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = NeoDimens.CardRadius,
            backgroundColor = colors.card,
            contentPadding = PaddingValues(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NeoStickerLabel(
                    text = "OFFLINE",
                    rotationDegrees = 2f,
                    backgroundColor = colors.error,
                    textColor = NeoInkDark
                )

                Spacer(modifier = Modifier.height(16.dp))

                NeoLeadingIconSquare(
                    icon = Icons.Default.WifiOff,
                    contentDescription = "No internet connection",
                    size = 64.dp,
                    iconSize = 32.dp,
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
                    text = "Check your network settings and try again to load screen guard compatibility data.",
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
 * Neo-Brutalist card shown when a carrier/network IP blocking or timeout occurs,
 * advising the user to toggle Airplane mode on and off to obtain a fresh cellular IP.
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
            text = "IP RESET NEEDED",
            rotationDegrees = 2f,
            backgroundColor = AccentAmber,
            textColor = NeoInkDark,
            icon = Icons.Default.AirplanemodeActive
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NeoLeadingIconSquare(
                icon = Icons.Default.AirplanemodeActive,
                contentDescription = "Airplane Mode Suggestion",
                size = 44.dp,
                iconSize = 22.dp,
                tintColor = AccentAmber,
                iconColor = NeoInkDark
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Connection / IP Issue",
                    style = NeoTextStyles.CardTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = "SERVER BLOCKED OR TIMED OUT",
                    style = NeoTextStyles.MonoSmall,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Turn Airplane Mode ON for 5 seconds, then turn it OFF to refresh your mobile IP address. Then tap Retry.",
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

/**
 * Format single card for copy and share per Part 3 user rules.
 */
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

/**
 * Format all results into one message per Part 3 user rules.
 */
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

/**
 * Executes sharing according to selected share method: "whatsapp" or "system".
 */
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

/**
 * Backward compatibility functions
 */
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

/**
 * "Share all results" Neo-Brutalist primary button with accent fill, thick border, hard shadow & chevron.
 */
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

/**
 * Neo-Brutalist card modifier preserving existing extension signature.
 */
@Composable
fun Modifier.appCardStyle(
    modifier: Modifier = Modifier,
    customShape: RoundedCornerShape? = null
): Modifier {
    val colors = NeoTheme.colors
    val design = LocalDesignConfig.current
    val radiusDp = design.cornerRadiusDp.coerceIn(20, 28).dp
    val shape = customShape ?: RoundedCornerShape(radiusDp)

    return this
        .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
        .neoHardShadow(
            cornerRadius = radiusDp,
            shadowColor = colors.shadow
        )
        .clip(shape)
        .background(colors.card)
        .border(NeoDimens.BorderWidth, colors.border, shape)
}

/**
 * Joined 58dp Neo-Brutalist Search Bar:
 * [Search Icon] [Text Field] [Clear X if typed] [Vertical Divider] [Mic] | [Flush Accent GO Block]
 * Focused or typed: border & search icon turn accent, hard shadow becomes accent @ 50%.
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
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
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
    val searchRadius = 16.dp
    val searchShape = RoundedCornerShape(searchRadius)
    val searchBorderColor = when {
        isListening -> colors.error
        isActive -> colors.accent
        else -> colors.border
    }
    val searchShadowColor = when {
        isListening -> colors.error.copy(alpha = 0.5f)
        isActive -> colors.accent.copy(alpha = 0.5f)
        else -> colors.shadow
    }
    val searchIconTint = when {
        isListening -> colors.error
        isActive -> colors.accent
        else -> colors.textPrimary
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Joined 58dp bar with flush right-edge GO block
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
                .height(58.dp)
                .neoHardShadow(
                    cornerRadius = searchRadius,
                    shadowColor = searchShadowColor
                )
                .clip(searchShape)
                .background(colors.card)
                .border(NeoDimens.BorderWidth, searchBorderColor, searchShape),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(14.dp))

            Icon(
                imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Search,
                contentDescription = if (isListening) "Listening" else "Search Icon",
                tint = searchIconTint,
                modifier = Modifier.size(21.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterStart
            ) {
                val activeValue = if (isListening && partialVoiceText.isNotEmpty()) {
                    TextFieldValue(text = partialVoiceText, selection = TextRange(partialVoiceText.length))
                } else {
                    textFieldValue
                }

                if (activeValue.text.isEmpty()) {
                    Text(
                        text = if (isListening) "LISTENING... SPEAK NOW" else placeholderText,
                        style = if (isListening) NeoTextStyles.MonoSmall else NeoTextStyles.Body.copy(fontSize = 14.5.sp),
                        color = if (isListening) colors.error else colors.textSecondary.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                BasicTextField(
                    value = activeValue,
                    onValueChange = { newVal ->
                        textFieldValue = newVal
                        onQueryChange(newVal.text)
                    },
                    singleLine = true,
                    textStyle = NeoTextStyles.Body.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSearch()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_field_input")
                        .onFocusChanged { isFocused = it.isFocused }
                )
            }

            // Clear (X) button before vertical divider when typed
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onQueryChange("")
                        }
                        .testTag("clear_search_query"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Vertical divider + Mic icon
            if (voiceSearchEnabled) {
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .height(26.dp)
                        .background(colors.divider)
                )

                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .fillMaxHeight()
                        .background(if (isListening) colors.error.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onVoiceClick()
                        }
                        .testTag("voice_search_button"),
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

            // Flush right-edge GO block with its own 2.5dp left border and accent fill
            val goInteraction = remember { MutableInteractionSource() }
            val goPressed by goInteraction.collectIsPressedAsState()

            Box(
                modifier = Modifier
                    .width(NeoDimens.BorderWidth)
                    .fillMaxHeight()
                    .background(searchBorderColor)
            )

            Box(
                modifier = Modifier
                    .width(64.dp)
                    .fillMaxHeight()
                    .background(if (goPressed) colors.selectedChipBg else colors.accent)
                    .clickable(
                        interactionSource = goInteraction,
                        indication = null
                    ) {
                        focusManager.clearFocus()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSearch()
                    }
                    .testTag("search_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "GO",
                    style = NeoTextStyles.Button.copy(fontSize = 15.sp, letterSpacing = 1.2.sp),
                    color = if (goPressed) colors.selectedChipText else colors.onAccent
                )
            }
        }

        // Idle hint under the bar in mono
        if (query.isEmpty() && !isListening) {
            Text(
                text = "TIP · TYPE 2+ CHARACTERS OR USE VOICE",
                style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp)
            )
        }

        // Live voice speech feedback while listening
        AnimatedVisibility(
            visible = isListening,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            NeoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                cornerRadius = 16.dp,
                backgroundColor = colors.secondaryCard,
                borderColor = colors.error,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(colors.error)
                            .border(1.5.dp, colors.border, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (partialVoiceText.isNotBlank()) partialVoiceText else "Listening... (e.g. \"V70 Elite\", \"Reno 12\")",
                        style = NeoTextStyles.Body,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "TAP MIC",
                        style = NeoTextStyles.MonoSmall,
                        color = colors.error
                    )
                }
            }
        }

        // "Did you mean:" suggestions chips
        if (didYouMeanSuggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            NeoCard(
                modifier = Modifier.fillMaxWidth(),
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
                        text = "DID YOU MEAN",
                        rotationDegrees = -2f,
                        backgroundColor = colors.accent,
                        textColor = colors.onAccent,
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
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSuggestionClick(suggestion)
                            }
                        )
                    }
                }
            }
        }

        // Auto-suggestions row while typing
        if (filteredSuggestions.isNotEmpty() && isFocused) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onQueryChange(suggestion)
                            focusManager.clearFocus()
                            onSearch()
                        }
                    )
                }
            }
        }

        // Recent searches chips row
        if (recentSearches.isNotEmpty() && query.isEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            RecentSearchesRow(
                searches = recentSearches,
                onSearchClick = { q ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRecentSearchClick(q)
                },
                onDeleteClick = { q ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDeleteRecentSearch(q)
                }
            )
        }
    }
}

/**
 * Category Chip Row with Parent and Subcategory hierarchy in Neo-Brutalist chips.
 */
@Composable
fun CategoryChipRow(
    categories: List<CategoryItem>,
    selectedCategoryId: String,
    onCategorySelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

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
                    label = "ALL BRANDS",
                    selected = selectedCategoryId.isEmpty(),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                    label = parent.title.uppercase(),
                    selected = activeParentTitle == parent.title,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                        label = subcat.title.uppercase(),
                        selected = selectedCategoryId == subcat.id,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
 * Product Card for Meibo server styled in Neo-Brutalism matching the mockup.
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val design = LocalDesignConfig.current
    val colors = NeoTheme.colors
    val pad = if (design.isCompact) 14.dp else 18.dp
    val cardRadius = design.cornerRadiusDp.coerceIn(20, 28).dp

    val cardFormattedText = remember(product, includeDetails) {
        formatSingleCardText(
            productName = product.title,
            modelCode = product.title,
            category = product.categoryTitle.ifEmpty { null },
            compatibleModels = product.mobiles,
            includeDetails = includeDetails
        )
    }

    val darkTagBg = if (colors.isDark) NeoDarkBackground else NeoInkDark
    val darkTagFg = if (colors.isDark) NeoDarkTextPrimary else Color.White
    val subtitleText = remember(product) {
        buildString {
            if (product.goodsNo.isNotBlank()) {
                append(product.goodsNo.uppercase())
            } else {
                append("MEIBO CATALOG")
            }
            if (product.stock > 0) {
                append(" · STOCK ${product.stock}")
            }
        }
    }

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("product_card_${product.id}"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(pad)
    ) {
        // Top row: 64dp bordered thumbnail + bold title (2 lines max) + top-right copy button + mono subtitle + flat dark tag
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItemImage(
                imageUrl = product.imageUrl,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(14.dp))
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = product.title,
                        style = NeoTextStyles.CardTitle.copy(
                            fontSize = if (design.isCompact) 15.sp else 17.sp,
                            lineHeight = if (design.isCompact) 19.sp else 21.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    NeoIconButton(
                        icon = Icons.Default.ContentCopy,
                        contentDescription = "Copy name ${product.title}",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCopyClick(product.title)
                        },
                        size = 32.dp,
                        iconSize = 15.dp,
                        backgroundColor = colors.secondaryCard,
                        cornerRadius = 9.dp
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = subtitleText,
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Flat unrotated dark-filled tag
                NeoFlatTag(
                    text = product.categoryTitle.ifEmpty { "SCREEN GUARD" },
                    backgroundColor = darkTagBg,
                    textColor = darkTagFg
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(12.dp))

        // Section row: MODELS + count badge on left; labeled COPY (neutral) and SHARE (accent) on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "MODELS",
                    style = NeoTextStyles.MonoSmall.copy(letterSpacing = 1.2.sp),
                    color = colors.textSecondary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.secondaryCard)
                        .border(1.5.dp, colors.border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${product.mobiles.size}",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeoCardActionButton(
                    label = "COPY",
                    icon = Icons.Default.ContentCopy,
                    backgroundColor = colors.secondaryCard,
                    contentColor = colors.textPrimary,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCopyClick(cardFormattedText)
                    }
                )

                NeoCardActionButton(
                    label = "SHARE",
                    icon = Icons.Default.Share,
                    backgroundColor = colors.accent,
                    contentColor = colors.onAccent,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        executeAppShare(context, cardFormattedText, shareMethod)
                        onShareClick(product)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        DeviceChips(
            devices = product.mobiles,
            searchHighlight = searchHighlight,
            highlightColor = colors.accent,
            onModelClick = { model ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCopyClick(model)
            }
        )
    }
}

/**
 * Product Card for NE-Minute server styled in Neo-Brutalism matching the mockup.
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val design = LocalDesignConfig.current
    val colors = NeoTheme.colors
    val pad = if (design.isCompact) 14.dp else 18.dp
    val cardRadius = design.cornerRadiusDp.coerceIn(20, 28).dp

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

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ne_minute_card_${item.title}"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(pad)
    ) {
        // Top row: 64dp bordered thumbnail + bold title (2 lines max) + top-right copy button + mono subtitle + flat accent tag
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItemImage(
                imageUrl = item.imageUrl,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(14.dp))
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.title,
                        style = NeoTextStyles.CardTitle.copy(
                            fontSize = if (design.isCompact) 15.sp else 17.sp,
                            lineHeight = if (design.isCompact) 19.sp else 21.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    NeoIconButton(
                        icon = Icons.Default.ContentCopy,
                        contentDescription = "Copy name ${item.title}",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCopyClick(item.title)
                        },
                        size = 32.dp,
                        iconSize = 15.dp,
                        backgroundColor = colors.secondaryCard,
                        cornerRadius = 9.dp
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = item.type.ifEmpty { "TEMPERED GLASS" }.uppercase(),
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Flat unrotated accent-filled tag for NE-Minute
                NeoFlatTag(
                    text = "NE-MINUTE TEMPER",
                    backgroundColor = colors.accent,
                    textColor = colors.onAccent
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(12.dp))

        val totalDevices = if (item.deviceGroups.isNotEmpty()) item.deviceGroups.sumOf { it.devices.size } else item.compatibleDevices.size
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "DEVICES",
                    style = NeoTextStyles.MonoSmall.copy(letterSpacing = 1.2.sp),
                    color = colors.textSecondary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.secondaryCard)
                        .border(1.5.dp, colors.border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$totalDevices",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeoCardActionButton(
                    label = "COPY",
                    icon = Icons.Default.ContentCopy,
                    backgroundColor = colors.secondaryCard,
                    contentColor = colors.textPrimary,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCopyClick(cardFormattedText)
                    }
                )

                NeoCardActionButton(
                    label = "SHARE",
                    icon = Icons.Default.Share,
                    backgroundColor = colors.accent,
                    contentColor = colors.onAccent,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        executeAppShare(context, cardFormattedText, shareMethod)
                        onShareClick(item)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (item.deviceGroups.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                item.deviceGroups.forEachIndexed { index, group ->
                    if (index > 0) Spacer(modifier = Modifier.height(12.dp))
                    val rawName = group.groupName.trim().uppercase()
                    val labelText = if (rawName.contains("MODEL CODE")) rawName else "$rawName (MODEL CODE)"
                    Text(
                        text = labelText,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp, letterSpacing = 1.sp),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    DeviceChips(
                        devices = group.devices,
                        searchHighlight = searchHighlight,
                        highlightColor = colors.accent,
                        onModelClick = { dev ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCopyClick(dev)
                        }
                    )
                }
            }
        } else {
            if (item.title.isNotBlank()) {
                Text(
                    text = "${item.title.trim().uppercase()} (MODEL CODE)",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp, letterSpacing = 1.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            DeviceChips(
                devices = item.compatibleDevices,
                searchHighlight = searchHighlight,
                highlightColor = colors.accent,
                onModelClick = { dev ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCopyClick(dev)
                }
            )
        }
    }
}

/**
 * Flat Neo-Brutalist skeleton loader using solid blocks and animated segmented progress (NO gradients).
 */
@Composable
fun SkeletonLoadingList(modifier: Modifier = Modifier, count: Int = 4) {
    val colors = NeoTheme.colors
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
                    text = "LOADING COMPATIBILITY DATA...",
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
            NeoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NeoDimens.CardRadius,
                backgroundColor = colors.card,
                contentPadding = PaddingValues(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .height(18.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.switchOffTrack)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.35f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.switchOffTrack)
                )
                Spacer(modifier = Modifier.height(14.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .width(74.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.switchOffTrack)
                                .border(1.5.dp, colors.border.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Empty state card with Neo-Brutalist styling and technician tips.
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
                    text = "NO MATCHES",
                    rotationDegrees = -2f,
                    backgroundColor = colors.secondaryCard,
                    textColor = colors.textPrimary
                )

                Spacer(modifier = Modifier.height(14.dp))

                NeoLeadingIconSquare(
                    icon = Icons.Default.SearchOff,
                    size = 56.dp,
                    iconSize = 28.dp,
                    tintColor = colors.accent,
                    iconColor = colors.onAccent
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
                    text = "TECHNICIAN TIPS",
                    style = NeoTextStyles.MonoSmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "• Try entering just the model number (e.g. \"V70\")\n• Remove \"Pro\" or \"5G\" for broader cross-matches\n• Check both Meibo & NE-Minute tabs below",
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
 * Recent searches row with rotated sticker pill label and NeoChips.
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
        NeoStickerLabel(
            text = "RECENT SEARCHES",
            rotationDegrees = -2f,
            backgroundColor = colors.secondaryCard,
            textColor = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(8.dp))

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
                                .border(1.5.dp, colors.border, CircleShape)
                                .clickable { onDeleteClick(search.query) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Delete",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(11.dp)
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
 * 64dp product thumbnail loader:
 * - Loads product image when imageUrl is present
 * - Shows tempered glass fallback icon when imageUrl is empty
 * - Shows search icon when the image fails to load
 */
@Composable
fun ItemImage(
    imageUrl: String,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    if (imageUrl.isNotEmpty()) {
        var isError by remember(imageUrl) { mutableStateOf(false) }
        val context = LocalContext.current
        val imageRequest = ImageRequest.Builder(context)
            .data(imageUrl)
            .crossfade(true)
            .size(256)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()

        if (!isError) {
            AsyncImage(
                model = imageRequest,
                contentDescription = "Product image",
                modifier = modifier.background(colors.secondaryCard),
                contentScale = ContentScale.Crop,
                onError = { isError = true }
            )
        } else {
            Box(
                modifier = modifier.background(colors.secondaryCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Image unavailable",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(24.dp)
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
    onModelClick: (String) -> Unit = {}
) {
    var isExpanded by remember { mutableStateOf(false) }
    val displayLimit = 6
    val hasMore = devices.size > displayLimit
    val colors = NeoTheme.colors

    val sortedDevices = remember(devices, searchHighlight) {
        if (searchHighlight.isBlank()) devices
        else {
            val q = SmartQueryEngine.normalizeAlphanumeric(searchHighlight)
            if (q.isEmpty()) devices
            else devices.sortedByDescending { dev ->
                val devClean = SmartQueryEngine.normalizeAlphanumeric(dev)
                when {
                    devClean == q -> 3
                    devClean.startsWith(q) -> 2
                    devClean.contains(q) -> 1
                    else -> 0
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val listToRender = if (!isExpanded && hasMore) sortedDevices.take(displayLimit) else sortedDevices
            listToRender.forEach { device ->
                DeviceChipItem(
                    device = device,
                    searchHighlight = searchHighlight,
                    highlightColor = highlightColor,
                    onClick = { onModelClick(device) }
                )
            }

            if (!isExpanded && hasMore) {
                val remaining = sortedDevices.size - displayLimit
                NeoDashedChip(
                    label = "+$remaining MORE",
                    onClick = { isExpanded = true },
                    cornerRadius = 11.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (hasMore) {
            Spacer(modifier = Modifier.height(10.dp))
            NeoSecondaryButton(
                text = if (isExpanded) "SHOW LESS" else "SHOW ALL (${devices.size})",
                leadingIcon = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                onClick = { isExpanded = !isExpanded },
                backgroundColor = colors.secondaryCard,
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            )
        }
    }
}

/**
 * Model chip without copy icon:
 * - Tapping copies that model name
 * - Matched/searched model gets accent fill + leading star icon
 */
@Composable
fun DeviceChipItem(
    device: String,
    searchHighlight: String,
    highlightColor: Color,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors
    val isHighlighted = remember(device, searchHighlight) {
        if (searchHighlight.isBlank()) false
        else {
            val q = SmartQueryEngine.normalizeAlphanumeric(searchHighlight)
            val d = SmartQueryEngine.normalizeAlphanumeric(device)
            q.isNotEmpty() && d.contains(q)
        }
    }

    val shape = RoundedCornerShape(11.dp)
    val bg = if (isHighlighted) highlightColor else colors.secondaryCard
    val fg = if (isHighlighted) colors.onAccent else colors.textPrimary
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = Modifier
            .graphicsLayer {
                if (isPressed) {
                    translationX = 1.5.dp.toPx()
                    translationY = 1.5.dp.toPx()
                }
            }
            .clip(shape)
            .background(if (isPressed) colors.selectedChipBg else bg)
            .border(2.dp, colors.border, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isHighlighted) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Matched model",
                    tint = if (isPressed) colors.selectedChipText else fg,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = device,
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 11.sp,
                    letterSpacing = 0.3.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (isPressed) colors.selectedChipText else fg
            )
        }
    }
}

/**
 * Live Neo-Brutalist Preview Card in Settings responding to Theme, Accent Color, Corner Radius & Density.
 */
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
    val radius = cornerRadiusDp.coerceIn(20, 28).dp

    NeoCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = radius,
        backgroundColor = colors.secondaryCard,
        contentPadding = PaddingValues(if (isCompact) 14.dp else 18.dp)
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
                    size = 42.dp,
                    iconSize = 20.dp
                )
                Column {
                    Text(
                        text = "V70 Elite 5D Glass",
                        style = NeoTextStyles.CardTitle.copy(fontSize = if (isCompact) 14.sp else 16.sp),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "ACCENT: ${accentColor.uppercase()} • ${radius.value.toInt()}DP",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                        color = colors.textSecondary
                    )
                }
            }

            NeoStickerLabel(
                text = "MATCH",
                rotationDegrees = 2f,
                backgroundColor = colors.accent,
                textColor = colors.onAccent
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DeviceChipItem(
                device = "V70 Elite",
                searchHighlight = "V70",
                highlightColor = colors.accent,
                onClick = {}
            )
            DeviceChipItem(
                device = "V70 Pro",
                searchHighlight = "",
                highlightColor = colors.accent,
                onClick = {}
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        NeoProgressSegments(totalSegments = 4, filledSegments = 3, segmentHeight = 10.dp)
    }
}

// ================= BRAND LOGOS (FLAT NEO-BRUTALIST) =================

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
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp
                ),
                color = colors.textPrimary
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.accent)
                    .border(1.5.dp, colors.border, RoundedCornerShape(3.dp))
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
                        fontWeight = FontWeight.Black,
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
                        fontWeight = FontWeight.Black,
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
 * 3-slide Neo-Brutalist intro modal with rotated sticker badge and segmented progress bar.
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
                "Switch brands",
                "Use the Meibo and NE-Minute tabs at the bottom to check both catalogs."
            ),
            Triple(
                Icons.Default.Share,
                "Copy & Share",
                "Tap copy or WhatsApp on any result to share compatible models instantly."
            )
        )
    }

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = slides[currentSlide].second,
        badgeText = "TIP ${currentSlide + 1} OF 3",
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
            segmentHeight = 12.dp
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
 * Compact Neo-Brutalist banner shown at the top of search results whenever SmartQueryEngine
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
    val badgeColor = if (resolution.isLastResortTrim) AccentAmber else colors.accent
    val badgeTextColor = if (resolution.isLastResortTrim) NeoInkDark else colors.onAccent
    val badgeLabel = if (resolution.isLastResortTrim) "VERIFY FIT" else "AUTO-MATCHED"

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fallback_match_banner"),
        cornerRadius = 18.dp,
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
                rotationDegrees = -2f,
                backgroundColor = badgeColor,
                textColor = badgeTextColor,
                icon = if (resolution.isLastResortTrim) Icons.Default.WarningAmber else Icons.Default.AutoAwesome
            )

            Column(modifier = Modifier.weight(1f)) {
                if (showFallback) {
                    Text(
                        text = "AUTO-MATCHED: \"${resolution.matchedQuery}\"",
                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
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
                        text = "TWIN SCREEN ALIASES AVAILABLE",
                        style = NeoTextStyles.MonoSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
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
                text = if (resolution.aliasSuggestions.isNotEmpty()) "TWIN MODELS & TRIED QUERIES" else "ALTERNATIVE QUERIES",
                style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp, letterSpacing = 1.sp),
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

