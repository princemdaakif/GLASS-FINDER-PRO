package com.glassfinderpro.aakif

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private val QUICK_COMBO_EXAMPLES = listOf(
    "OPPO A3X",
    "VIVO T5",
    "REDMI NOTE 13",
    "REALME C55",
    "SAMSUNG A14 5G"
)

private fun comboTextStyle(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabular: Boolean = false
) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

/**
 * **AI Display Combo** — automated in-app Google AI Mode (`udm=50`) lookup tool for
 * Glass Finder by AAKIF.
 *
 * - Step 1: Instant `0ms` Room offline cache check (`display_combo_cache`).
 * - Step 2: Automated, hardened in-app `WebView` lookup (zero external Chrome, zero API keys,
 *   zero `@JavascriptInterface` bridges, strict HTTPS Google host allowlist).
 * - Step 3: Live polling + DOM text extraction into clean cross-compatible model rows, panel specs,
 *   technician notes, copy/share actions, and expandable raw AI Mode excerpt.
 */
@Composable
fun DisplayComboScreen(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    val repository = remember {
        DisplayComboRepository(AppDatabase.getDatabase(context).displayComboDao())
    }
    val recentEntities by repository.observeRecent(20).collectAsStateWithLifecycle(initialValue = emptyList())

    var queryText by remember { mutableStateOf("") }
    var selectedPart by remember { mutableStateOf(ComboPartType.DISPLAY_COMBO) }
    var activeResult by remember { mutableStateOf<DisplayComboResult?>(null) }
    var activeLookupUrl by remember { mutableStateOf<String?>(null) }
    var activeLookupModel by remember { mutableStateOf("") }
    var activeLookupPart by remember { mutableStateOf(ComboPartType.DISPLAY_COMBO) }

    var isSearching by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Opening AI Mode...") }
    var needsUserAction by remember { mutableStateOf(false) }
    var userActionBanner by remember { mutableStateOf("") }
    var showLiveWebView by remember { mutableStateOf(false) }
    var showRawExcerpt by remember { mutableStateOf(false) }
    var webProgress by remember { mutableIntStateOf(0) }
    var lookupStartedAtMs by remember { mutableLongStateOf(0L) }
    var lookupElapsedSec by remember { mutableIntStateOf(0) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webSessionId by remember { mutableIntStateOf(0) }

    BackHandler(enabled = true) {
        if (showLiveWebView) {
            showLiveWebView = false
        } else {
            onBackClick()
        }
    }

    fun stopActiveLookup(message: String? = null) {
        webSessionId++
        isSearching = false
        needsUserAction = false
        userActionBanner = ""
        webProgress = 0
        try {
            webViewRef?.stopLoading()
        } catch (_: Exception) {
        }
        if (message != null) showSnackbar(message)
    }

    fun finalizeExtractedPayload(
        payload: AiModeExtractionPayload,
        targetModel: String,
        targetPart: ComboPartType,
        url: String,
        allowPartialSave: Boolean = false
    ): Boolean {
        val parsed = DisplayComboParser.extractComboResult(
            rawText = payload.text,
            queryModel = targetModel,
            partType = targetPart,
            sourceUrl = url,
            bullets = payload.bullets
        )
        val hasRealModels = parsed.compatibleModels.isNotEmpty()
        val isMeaningful = DisplayComboParser.isMeaningfulAnswer(payload.text, payload.bullets)

        if (!hasRealModels && (!allowPartialSave || !isMeaningful)) {
            return false
        }

        activeResult = parsed
        isSearching = false
        needsUserAction = false
        userActionBanner = ""
        showLiveWebView = false
        errorBanner = null
        showRawExcerpt = !hasRealModels && parsed.rawExcerpt.isNotBlank()

        if (hasRealModels) {
            scope.launch {
                repository.saveResult(parsed)
            }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            showSnackbar("Found ${parsed.compatibleModels.size} compatible models")
        } else {
            showSnackbar("No distinct models parsed — open excerpt or Live Page to verify.")
        }
        return true
    }

    fun triggerLiveLookup(rawModel: String, partType: ComboPartType) {
        val normalized = DisplayComboEngine.normalizeModelKey(rawModel)
        if (normalized.length < 2) return
        val url = DisplayComboEngine.buildAiModeUrl(normalized, partType)
        activeLookupModel = normalized
        activeLookupPart = partType
        activeLookupUrl = url
        errorBanner = null
        needsUserAction = false
        userActionBanner = ""
        isSearching = true
        statusText = "Opening AI Mode for $normalized..."
        lookupStartedAtMs = System.currentTimeMillis()
        lookupElapsedSec = 0
        webProgress = 12
        webSessionId++
        webViewRef?.loadUrl(url)
    }

    fun submitSearch(rawModel: String, forceLive: Boolean = false) {
        val clean = rawModel.trim()
        val normalized = DisplayComboEngine.normalizeModelKey(clean)
        if (normalized.length < 2) {
            showSnackbar("Enter a phone model (e.g. OPPO A3X).")
            return
        }
        queryText = normalized
        keyboard?.hide()
        errorBanner = null
        scope.launch {
            if (!forceLive) {
                val cached = repository.getCached(normalized, selectedPart)
                if (cached != null) {
                    stopActiveLookup()
                    activeResult = cached
                    activeLookupUrl = cached.sourceUrl.ifBlank { DisplayComboEngine.buildAiModeUrl(normalized, selectedPart) }
                    showRawExcerpt = false
                    showLiveWebView = false
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    return@launch
                }
            }
            triggerLiveLookup(normalized, selectedPart)
        }
    }

    fun extractManuallyNow() {
        val wv = webViewRef ?: return
        val model = activeLookupModel.ifBlank { DisplayComboEngine.normalizeModelKey(queryText) }
        if (model.isBlank()) return
        statusText = "Extracting from page..."
        wv.evaluateJavascript(DisplayComboEngine.buildExtractionJs()) { evalResult ->
            val payload = DisplayComboEngine.parseJsPayloadDetailed(evalResult)
            val accepted = finalizeExtractedPayload(
                payload = payload,
                targetModel = model,
                targetPart = activeLookupPart,
                url = wv.url ?: activeLookupUrl.orEmpty(),
                allowPartialSave = true
            )
            if (!accepted) {
                showSnackbar(
                    if (payload.isStreaming) "AI Mode is still generating — wait a few seconds."
                    else "No AI Mode reply found yet — scroll or wait on Live Page."
                )
            }
        }
    }

    // Automated DOM readiness poller for the active in-app WebView session
    // Waits until AI Mode finishes streaming real non-echo reply bullets/models.
    LaunchedEffect(webSessionId, isSearching, activeLookupUrl) {
        if (!isSearching || activeLookupUrl.isNullOrBlank()) return@LaunchedEffect
        val mySession = webSessionId
        var lastSignature = ""
        var lastPayload: AiModeExtractionPayload? = null
        var stableHits = 0
        var tick = 0

        delay(2200L)
        while (isSearching && mySession == webSessionId && tick < 28) {
            tick++
            lookupElapsedSec = ((System.currentTimeMillis() - lookupStartedAtMs) / 1000L).toInt()
            val wv = webViewRef
            if (wv != null) {
                var evalDone = false
                var payload = AiModeExtractionPayload("loading", "", emptyList(), isStreaming = true)
                wv.evaluateJavascript(DisplayComboEngine.buildExtractionJs()) { raw ->
                    payload = DisplayComboEngine.parseJsPayloadDetailed(raw)
                    evalDone = true
                }
                var waitMs = 0L
                while (!evalDone && waitMs < 900L) {
                    delay(50L)
                    waitMs += 50L
                }
                if (mySession != webSessionId || !isSearching) break

                when (payload.status) {
                    "captcha" -> {
                        needsUserAction = true
                        showLiveWebView = true
                        userActionBanner = "Complete Google verification below, then tap Extract Now."
                        statusText = "Waiting for verification..."
                        stableHits = 0
                    }
                    "consent" -> {
                        needsUserAction = true
                        showLiveWebView = true
                        userActionBanner = "Accept or continue below, then tap Extract Now."
                        statusText = "Waiting for consent..."
                        stableHits = 0
                    }
                    "ready" -> {
                        val isReal = DisplayComboParser.isMeaningfulAnswer(payload.text, payload.bullets)
                        if (!isReal || payload.isStreaming) {
                            statusText = if (payload.isStreaming) "AI Mode is generating list..." else "Waiting for real AI reply..."
                            stableHits = 0
                        } else {
                            needsUserAction = false
                            userActionBanner = ""
                            statusText = "Reading compatible combos..."
                            val sig = "${payload.bullets.size}|${payload.text.length}|${payload.bullets.firstOrNull().orEmpty()}"
                            val previewParsed = DisplayComboParser.extractComboResult(
                                rawText = payload.text,
                                queryModel = activeLookupModel,
                                partType = activeLookupPart,
                                sourceUrl = wv.url ?: activeLookupUrl.orEmpty(),
                                bullets = payload.bullets
                            )
                            lastPayload = payload
                            if (sig == lastSignature && previewParsed.compatibleModels.isNotEmpty()) {
                                stableHits++
                            } else {
                                stableHits = if (previewParsed.compatibleModels.isNotEmpty() && payload.bullets.size >= 2) 1 else 0
                            }
                            lastSignature = sig
                            if (stableHits >= 2) {
                                statusText = "Extracting models..."
                                finalizeExtractedPayload(
                                    payload = payload,
                                    targetModel = activeLookupModel,
                                    targetPart = activeLookupPart,
                                    url = wv.url ?: activeLookupUrl.orEmpty(),
                                    allowPartialSave = false
                                )
                                break
                            }
                        }
                    }
                    else -> {
                        statusText = when {
                            tick < 5 -> "Loading Google AI Mode..."
                            tick < 12 -> "Waiting for AI response..."
                            else -> "Still waiting on Google..."
                        }
                    }
                }
            }
            delay(1200L)
        }

        if (isSearching && mySession == webSessionId) {
            val fallback = lastPayload
            val committed = if (fallback != null) {
                finalizeExtractedPayload(
                    payload = fallback,
                    targetModel = activeLookupModel,
                    targetPart = activeLookupPart,
                    url = webViewRef?.url ?: activeLookupUrl.orEmpty(),
                    allowPartialSave = true
                )
            } else {
                false
            }
            if (!committed) {
                isSearching = false
                if (!needsUserAction) {
                    errorBanner = "No matching models were extracted from AI Mode yet. Tap Open Live Page to view or complete the reply, then tap Extract Now."
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                webViewRef?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    clearHistory()
                    removeAllViews()
                    destroy()
                }
            } catch (_: Exception) {
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("display_combo_screen")
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (showLiveWebView) showLiveWebView = false else onBackClick()
                },
                modifier = Modifier.testTag("display_combo_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "AI Display Combo",
                        style = comboTextStyle(17f, FontWeight.Bold, colors.textPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "AUTO",
                            style = comboTextStyle(9.5f, FontWeight.Bold, colors.accent),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "In-app AI Mode • Offline Room cache",
                    style = comboTextStyle(11.5f, FontWeight.Normal, colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (activeLookupUrl != null || isSearching) {
                IconButton(
                    onClick = { showLiveWebView = !showLiveWebView },
                    modifier = Modifier.testTag("display_combo_toggle_webview")
                ) {
                    Icon(
                        imageVector = if (showLiveWebView) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showLiveWebView) "Hide live AI page" else "Show live AI page",
                        tint = if (showLiveWebView) colors.accent else colors.textPrimary
                    )
                }
            }
        }
        NeoDivider()

        // Main Content + Embedded Hardened In-App WebView
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Visible UI layer
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (showLiveWebView) 0f else 1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Search & Part Selector Card
                item(key = "search_card") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = queryText,
                                onValueChange = { queryText = it.uppercase(Locale.US) },
                                placeholder = {
                                    Text(
                                        "Enter phone model (e.g. OPPO A3X)",
                                        style = comboTextStyle(14f, color = colors.textSecondary)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = colors.accent
                                    )
                                },
                                trailingIcon = {
                                    if (queryText.isNotEmpty()) {
                                        IconButton(onClick = { queryText = "" }) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Clear model",
                                                tint = colors.textSecondary
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = comboTextStyle(15f, FontWeight.SemiBold, colors.textPrimary),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Search
                                ),
                                keyboardActions = KeyboardActions(
                                    onSearch = { submitSearch(queryText, forceLive = false) }
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.border,
                                    focusedContainerColor = colors.card,
                                    unfocusedContainerColor = colors.card
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("display_combo_input")
                            )

                            // Part type selector chips
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(ComboPartType.entries, key = { it.id }) { part ->
                                    val selected = part == selectedPart
                                    val icon = when (part) {
                                        ComboPartType.DISPLAY_COMBO -> Icons.Default.Smartphone
                                        ComboPartType.TOUCH_GLASS -> Icons.Default.TouchApp
                                        ComboPartType.BATTERY -> Icons.Default.BatteryChargingFull
                                        ComboPartType.CHARGING_BOARD -> Icons.Default.Usb
                                    }
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedPart = part
                                            if (queryText.isNotBlank() && activeResult != null) {
                                                submitSearch(queryText, forceLive = false)
                                            }
                                        },
                                        shape = CircleShape,
                                        color = if (selected) colors.accent.copy(alpha = 0.16f) else colors.secondaryCard,
                                        border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 40.dp)
                                            .testTag("combo_part_${part.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (selected) colors.accent else colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = part.label,
                                                style = comboTextStyle(
                                                    12f,
                                                    if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    if (selected) colors.accent else colors.textPrimary
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = { submitSearch(queryText, forceLive = false) },
                                enabled = queryText.trim().length >= 2 && !isSearching,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("display_combo_search_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Find Compatible ${selectedPart.shortLabel}",
                                    style = comboTextStyle(14.5f, FontWeight.Bold, colors.onAccent)
                                )
                            }
                        }
                    }
                }

                // Live Automated Extraction Progress Card
                item(key = "progress_card") {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSearching,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("display_combo_loading")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.2.dp,
                                        color = colors.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = statusText,
                                            style = comboTextStyle(13.5f, FontWeight.SemiBold, colors.textPrimary),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Running Google AI Mode in-app • ${lookupElapsedSec}s",
                                            style = comboTextStyle(11.5f, color = colors.textSecondary, tabular = true)
                                        )
                                    }
                                    TextButton(onClick = { stopActiveLookup("Lookup cancelled") }) {
                                        Text("Cancel", style = comboTextStyle(12f, FontWeight.SemiBold, colors.error))
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { (webProgress.coerceIn(10, 95) / 100f) },
                                    color = colors.accent,
                                    trackColor = colors.secondaryCard,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showLiveWebView = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Live Page", style = comboTextStyle(12f, FontWeight.Medium))
                                    }
                                    OutlinedButton(
                                        onClick = ::extractManuallyNow,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Extract Now", style = comboTextStyle(12f, FontWeight.Medium))
                                    }
                                }
                            }
                        }
                    }
                }

                // Error notice if auto-extract timed out
                if (!errorBanner.isNullOrBlank() && !isSearching) {
                    item(key = "error_banner") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.error.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = errorBanner!!,
                                    style = comboTextStyle(12.5f, FontWeight.Medium, colors.textPrimary)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { showLiveWebView = true }) {
                                        Text("Open Live Page", style = comboTextStyle(12f, FontWeight.SemiBold))
                                    }
                                    OutlinedButton(onClick = { submitSearch(queryText, forceLive = true) }) {
                                        Text("Retry", style = comboTextStyle(12f, FontWeight.SemiBold))
                                    }
                                }
                            }
                        }
                    }
                }

                // Structured Result Card
                activeResult?.let { res ->
                    item(key = "result_header") {
                        DisplayComboResultCard(
                            result = res,
                            showRawExcerpt = showRawExcerpt,
                            onToggleExcerpt = { showRawExcerpt = !showRawExcerpt },
                            onCopyAll = {
                                val text = buildShareText(res)
                                clipboard.setText(AnnotatedString(text))
                                showSnackbar("Copied compatible list")
                            },
                            onCopySingle = { name ->
                                clipboard.setText(AnnotatedString(name))
                                showSnackbar("Copied: $name")
                            },
                            onShare = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, buildShareText(res))
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, "Share ${res.displayModel} Combo List"))
                                }
                            },
                            onRecheckLive = { triggerLiveLookup(res.displayModel, res.partType) },
                            onViewSource = { showLiveWebView = true }
                        )
                    }
                }

                // Empty State Quick Examples (shown when no result & not searching)
                if (activeResult == null && !isSearching) {
                    item(key = "quick_examples") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Try a popular model",
                                style = comboTextStyle(12f, FontWeight.SemiBold, colors.textSecondary),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(QUICK_COMBO_EXAMPLES, key = { it }) { sample ->
                                    Surface(
                                        onClick = {
                                            queryText = sample
                                            submitSearch(sample, forceLive = false)
                                        },
                                        shape = CircleShape,
                                        color = colors.secondaryCard,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                    ) {
                                        Text(
                                            text = sample,
                                            style = comboTextStyle(12f, FontWeight.SemiBold, colors.textPrimary),
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Recent Offline Cached Lookups (Room Flow)
                if (recentEntities.isNotEmpty()) {
                    item(key = "recent_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Saved offline (${recentEntities.size})",
                                    style = comboTextStyle(12f, FontWeight.SemiBold, colors.textSecondary, tabular = true)
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        repository.clearAll()
                                        showSnackbar("Cleared cached combo lookups")
                                    }
                                }
                            ) {
                                Text("Clear", style = comboTextStyle(12f, FontWeight.Medium, colors.textSecondary))
                            }
                        }
                    }

                    items(recentEntities, key = { it.cacheKey }) { entity ->
                        val parsed = remember(entity) { DisplayComboEngine.entityToResult(entity, fromCache = true) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    queryText = parsed.displayModel
                                    selectedPart = parsed.partType
                                    activeResult = parsed
                                    activeLookupUrl = parsed.sourceUrl.ifBlank {
                                        DisplayComboEngine.buildAiModeUrl(parsed.displayModel, parsed.partType)
                                    }
                                    showRawExcerpt = false
                                    showLiveWebView = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhonelinkSetup,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = parsed.displayModel,
                                        style = comboTextStyle(14f, FontWeight.Bold, colors.textPrimary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${parsed.partType.shortLabel} • ${parsed.compatibleModels.size} models • ${DisplayComboEngine.formatRelativeTime(parsed.updatedAtMs)}",
                                        style = comboTextStyle(11.5f, color = colors.textSecondary, tabular = true),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch { repository.delete(parsed.modelKey, parsed.partType) }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete cached lookup",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "footer_note") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.8f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Always verify flex connector, backlight & IC revision before pasting.",
                            style = comboTextStyle(11.5f, color = colors.textSecondary.copy(alpha = 0.85f))
                        )
                    }
                }
            }

            // Hardened In-App WebView Host (background 1.dp while extracting, full-height when Live View / verification is open)
            Column(
                modifier = if (showLiveWebView) {
                    Modifier
                        .fillMaxSize()
                        .background(colors.background)
                } else {
                    Modifier
                        .size(1.dp)
                        .alpha(0f)
                }
            ) {
                if (showLiveWebView) {
                    Surface(
                        color = colors.card,
                        border = BorderStroke(0.5.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (needsUserAction && userActionBanner.isNotBlank()) userActionBanner
                                else "Google AI Mode (In-App)",
                                style = comboTextStyle(12f, FontWeight.Medium, colors.textPrimary),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = ::extractManuallyNow,
                                shape = CircleShape,
                                color = colors.accent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("display_combo_extract_now")
                            ) {
                                Text(
                                    text = "Extract Now",
                                    style = comboTextStyle(11.5f, FontWeight.Bold, colors.onAccent),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        createHardenedAiModeWebView(
                            ctx = ctx,
                            onProgressChanged = { p -> webProgress = p },
                            onPageStarted = { url ->
                                if (isSearching && url.contains("google.", ignoreCase = true)) {
                                    statusText = "Connected to Google AI Mode..."
                                }
                            },
                            onPageFinished = { _ ->
                                if (isSearching) {
                                    webProgress = webProgress.coerceAtLeast(65)
                                }
                            }
                        ).also { created ->
                            webViewRef = created
                            activeLookupUrl?.let { url -> created.loadUrl(url) }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createHardenedAiModeWebView(
    ctx: android.content.Context,
    onProgressChanged: (Int) -> Unit,
    onPageStarted: (String) -> Unit,
    onPageFinished: (String) -> Unit
): WebView {
    return WebView(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        CookieManager.getInstance().setAcceptCookie(true)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            userAgentString = MOBILE_CHROME_UA
            // Security hardening: no file/content access, no popups, HTTPS-only content
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            loadsImagesAutomatically = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgressChanged(newProgress)
            }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString()
                // Stay strictly inside Google HTTPS hosts — zero external Chrome or intent launches
                return !DisplayComboEngine.isAllowedAutoNavigationUrl(url)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (url != null) onPageStarted(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (url != null) onPageFinished(url)
            }
        }
    }
}

@Composable
private fun DisplayComboResultCard(
    result: DisplayComboResult,
    showRawExcerpt: Boolean,
    onToggleExcerpt: () -> Unit,
    onCopyAll: () -> Unit,
    onCopySingle: (String) -> Unit,
    onShare: () -> Unit,
    onRecheckLive: () -> Unit,
    onViewSource: () -> Unit
) {
    val colors = NeoTheme.colors
    val hasLiveModels = !result.fromCache && result.compatibleModels.isNotEmpty()
    val statusLabel = when {
        result.fromCache -> "Cached • ${DisplayComboEngine.formatRelativeTime(result.updatedAtMs)}"
        hasLiveModels -> "Live • AI Mode"
        else -> "No Models Parsed"
    }
    val statusBg = when {
        hasLiveModels -> colors.accent.copy(alpha = 0.16f)
        result.fromCache -> colors.secondaryCard
        else -> Color(0xFFF59E0B).copy(alpha = 0.14f)
    }
    val statusBorder = when {
        hasLiveModels -> colors.accent.copy(alpha = 0.4f)
        result.fromCache -> colors.border
        else -> Color(0xFFF59E0B).copy(alpha = 0.4f)
    }
    val statusTint = when {
        hasLiveModels -> colors.accent
        result.fromCache -> colors.textSecondary
        else -> Color(0xFFF59E0B)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(tween(200))
            .testTag("display_combo_result_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = result.displayModel,
                        style = comboTextStyle(19f, FontWeight.Bold, colors.textPrimary)
                    )
                    Text(
                        text = result.partType.label,
                        style = comboTextStyle(12.5f, FontWeight.Medium, colors.accent)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = statusBg,
                    border = BorderStroke(1.dp, statusBorder)
                ) {
                    Text(
                        text = statusLabel,
                        style = comboTextStyle(
                            11f,
                            FontWeight.SemiBold,
                            statusTint,
                            tabular = true
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Panel Summary Pill
            if (result.panelSummary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(0.5.dp, colors.border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = result.panelSummary,
                            style = comboTextStyle(12.5f, FontWeight.SemiBold, colors.textPrimary, tabular = true)
                        )
                    }
                }
            }

            // Action Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    ActionPill(
                        icon = Icons.Default.Refresh,
                        label = "Re-Check Live",
                        tint = colors.accent,
                        onClick = onRecheckLive,
                        modifier = Modifier.testTag("display_combo_recheck_live")
                    )
                }
                item {
                    ActionPill(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy List",
                        tint = colors.textPrimary,
                        onClick = onCopyAll
                    )
                }
                item {
                    ActionPill(
                        icon = Icons.Default.Share,
                        label = "Share",
                        tint = colors.textPrimary,
                        onClick = onShare
                    )
                }
                item {
                    ActionPill(
                        icon = Icons.Default.Language,
                        label = "View Source",
                        tint = colors.textSecondary,
                        onClick = onViewSource
                    )
                }
            }

            NeoDivider()

            // Cross-compatible models list
            if (result.compatibleModels.isNotEmpty()) {
                Text(
                    text = "Cross-Compatible Models (${result.compatibleModels.size})",
                    style = comboTextStyle(13f, FontWeight.Bold, colors.textPrimary, tabular = true)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    result.compatibleModels.forEachIndexed { idx, item ->
                        val confColor = when (item.confidence) {
                            ComboConfidence.DIRECT_FIT -> Color(0xFF22C55E)
                            ComboConfidence.SAME_FRAME -> colors.accent
                            ComboConfidence.VERIFY_FLEX -> Color(0xFFF59E0B)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(0.5.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCopySingle(item.name) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = comboTextStyle(12f, FontWeight.Bold, colors.textSecondary, tabular = true),
                                    modifier = Modifier.width(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.name,
                                        style = comboTextStyle(14f, FontWeight.SemiBold, colors.textPrimary)
                                    )
                                    if (item.note.isNotBlank()) {
                                        Text(
                                            text = item.note,
                                            style = comboTextStyle(11.5f, color = colors.textSecondary),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = confColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = item.confidence.label,
                                        style = comboTextStyle(10f, FontWeight.Bold, confColor),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "No distinct bulleted phone models parsed automatically. Open the AI Mode excerpt below or tap View Source to inspect the exact reply.",
                    style = comboTextStyle(12.5f, color = colors.textSecondary)
                )
            }

            // Technician Notes
            if (result.notes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accent.copy(alpha = 0.08f),
                    border = BorderStroke(0.5.dp, colors.accent.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Fitment Notes", style = comboTextStyle(12f, FontWeight.Bold, colors.accent))
                        Text(
                            text = result.notes,
                            style = comboTextStyle(12f, color = colors.textPrimary)
                        )
                    }
                }
            }

            // Expandable raw excerpt
            if (result.rawExcerpt.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleExcerpt)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (showRawExcerpt) "Hide AI Mode Excerpt" else "Show AI Mode Excerpt",
                        style = comboTextStyle(12f, FontWeight.SemiBold, colors.textSecondary)
                    )
                    Icon(
                        imageVector = if (showRawExcerpt) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (showRawExcerpt) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.background,
                        border = BorderStroke(0.5.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = result.rawExcerpt,
                            style = comboTextStyle(12f, color = colors.textSecondary),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = colors.secondaryCard,
        border = BorderStroke(0.5.dp, colors.border),
        modifier = modifier.defaultMinSize(minHeight = 40.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(label, style = comboTextStyle(11.5f, FontWeight.SemiBold, tint))
        }
    }
}

private fun buildShareText(result: DisplayComboResult): String {
    return buildString {
        appendLine("${result.displayModel} — ${result.partType.label}")
        if (result.panelSummary.isNotBlank()) appendLine("Panel: ${result.panelSummary}")
        if (result.compatibleModels.isNotEmpty()) {
            appendLine()
            appendLine("Compatible Models:")
            result.compatibleModels.forEachIndexed { i, m ->
                val extra = if (m.note.isNotBlank()) " (${m.note})" else ""
                appendLine("${i + 1}. ${m.name}$extra")
            }
        }
        if (result.notes.isNotBlank()) {
            appendLine()
            appendLine("Notes:")
            appendLine(result.notes)
        }
        appendLine()
        append("Checked with Glass Finder by AAKIF")
    }
}
