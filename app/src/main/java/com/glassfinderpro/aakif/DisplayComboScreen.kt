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
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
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
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private val QUICK_MODELS = listOf(
    "OPPO A3X",
    "VIVO T3X",
    "REDMI NOTE 13",
    "REALME C55",
    "SAMSUNG A14 5G"
)

private fun partsTextStyle(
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
 * **Parts & Display Combo** — complete Spare Parts Compatibility Finder for Glass Finder by AAKIF.
 *
 * - Visual horizontal selector for 10 spare-part types (`Display`, `Battery`, `CC Board`,
 *   `Middle Frame`, `SIM Tray`, `Ringer`, `Speaker`, `Back Panel`, `Cam Glass`, `Flex`).
 * - Dynamic part-aware Google Search AI Mode (`udm=50`) lookup inside a hardened in-app `WebView`.
 * - Real phone photos & specs for BOTH the Master Model Card and EVERY matching compatible device
 *   card fetched strictly from the app's existing `GsmArenaRepository` + Room `DeviceSpecDao` +
 *   `LruCache` + Coil headers (zero new photo APIs, zero API keys, zero fake data).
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
    val gsmRepo = remember { GsmArenaRepository.getInstance(context) }
    val recentEntities by repository.observeRecent(20).collectAsStateWithLifecycle(initialValue = emptyList())

    var queryText by remember { mutableStateOf("") }
    var selectedPart by remember { mutableStateOf(SparePartType.DISPLAY) }
    var activeResult by remember { mutableStateOf<DisplayComboResult?>(null) }
    var activeLookupUrl by remember { mutableStateOf<String?>(null) }
    var activeLookupModel by remember { mutableStateOf("") }
    var activeLookupPart by remember { mutableStateOf(SparePartType.DISPLAY) }

    // Real device specs & photos fetched via existing GsmArenaRepository (keyed by normalized model)
    val deviceSpecs = remember { mutableStateMapOf<String, DeviceSpecEntity?>() }
    val fetchingSpecs = remember { mutableStateMapOf<String, Boolean>() }

    // Real-time progress state
    var isSearching by remember { mutableStateOf(false) }
    var progressStep by remember { mutableIntStateOf(0) } // 1=AI Mode, 2=Reading, 3=Extracting, 4=Photos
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

    // Bound parallel photo/spec fetches to avoid overwhelming network/CPU
    LaunchedEffect(activeResult?.modelKey, activeResult?.compatibleModels) {
        val res = activeResult ?: return@LaunchedEffect
        val targets = buildList {
            add(res.displayModel)
            res.compatibleModels.forEach { add(it.name) }
        }.distinctBy { DisplayComboEngine.normalizeModelKey(it) }

        val semaphore = Semaphore(4)
        targets.forEach { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            if (key.length < 2 || deviceSpecs.containsKey(key) || fetchingSpecs[key] == true) return@forEach
            fetchingSpecs[key] = true
            launch(Dispatchers.IO) {
                semaphore.withPermit {
                    val spec = runCatching { gsmRepo.getOrFetchDeviceSpec(modelName) }.getOrNull()
                    deviceSpecs[key] = spec
                    fetchingSpecs.remove(key)
                }
            }
        }
    }

    BackHandler(enabled = true) {
        if (showLiveWebView) showLiveWebView = false else onBackClick()
    }

    fun stopActiveLookup(message: String? = null) {
        webSessionId++
        isSearching = false
        progressStep = 0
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
        targetPart: SparePartType,
        url: String,
        allowPartialSave: Boolean = false
    ): Boolean {
        val parsed = DisplayComboParser.extractComboResultForPart(
            rawText = payload.text,
            queryModel = targetModel,
            sparePart = targetPart,
            sourceUrl = url,
            bullets = payload.bullets
        )
        val hasRealModels = parsed.compatibleModels.isNotEmpty()
        val isMeaningful = DisplayComboParser.isMeaningfulAnswer(payload.text, payload.bullets)

        if (!hasRealModels && (!allowPartialSave || !isMeaningful)) {
            return false
        }

        progressStep = 4
        activeResult = parsed
        isSearching = false
        needsUserAction = false
        userActionBanner = ""
        showLiveWebView = false
        errorBanner = null
        showRawExcerpt = !hasRealModels && parsed.rawExcerpt.isNotBlank()

        if (hasRealModels) {
            scope.launch {
                repository.savePartResult(parsed)
            }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            showSnackbar("Found ${parsed.compatibleModels.size} matching ${targetPart.label.lowercase(Locale.US)} models")
        } else {
            showSnackbar("No distinct models parsed — open excerpt or Live Page to verify.")
        }
        return true
    }

    fun triggerLiveLookup(rawModel: String, partType: SparePartType) {
        val normalized = DisplayComboEngine.normalizeModelKey(rawModel)
        if (normalized.length < 2) return
        val url = DisplayComboEngine.buildPartAiModeUrl(normalized, partType)
        activeLookupModel = normalized
        activeLookupPart = partType
        activeLookupUrl = url
        errorBanner = null
        needsUserAction = false
        userActionBanner = ""
        isSearching = true
        progressStep = 1
        statusText = "Opening AI Mode for ${partType.label}..."
        lookupStartedAtMs = System.currentTimeMillis()
        lookupElapsedSec = 0
        webProgress = 12
        webSessionId++
        webViewRef?.loadUrl(url)
    }

    fun submitSearch(rawModel: String, partOverride: SparePartType = selectedPart, forceLive: Boolean = false) {
        val normalized = DisplayComboEngine.normalizeModelKey(rawModel)
        if (normalized.length < 2) {
            showSnackbar("Enter a phone model (e.g. ${partOverride.exampleHint}).")
            return
        }
        queryText = normalized
        selectedPart = partOverride
        keyboard?.hide()
        errorBanner = null

        scope.launch {
            if (!forceLive) {
                val cached = repository.getCachedForPart(normalized, partOverride)
                if (cached != null) {
                    stopActiveLookup()
                    activeResult = cached
                    activeLookupUrl = cached.sourceUrl.ifBlank {
                        DisplayComboEngine.buildPartAiModeUrl(normalized, partOverride)
                    }
                    showRawExcerpt = false
                    showLiveWebView = false
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    return@launch
                }
            }
            triggerLiveLookup(normalized, partOverride)
        }
    }

    fun extractManuallyNow() {
        val wv = webViewRef ?: return
        val model = activeLookupModel.ifBlank { DisplayComboEngine.normalizeModelKey(queryText) }
        if (model.isBlank()) return
        progressStep = 3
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

    // Automated DOM polling loop waiting for real non-echo bullets/models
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
                        progressStep = 2
                        stableHits = 0
                    }
                    "consent" -> {
                        needsUserAction = true
                        showLiveWebView = true
                        userActionBanner = "Accept or continue below, then tap Extract Now."
                        statusText = "Waiting for consent..."
                        progressStep = 2
                        stableHits = 0
                    }
                    "ready" -> {
                        val isReal = DisplayComboParser.isMeaningfulAnswer(payload.text, payload.bullets)
                        if (!isReal || payload.isStreaming) {
                            progressStep = 2
                            statusText = if (payload.isStreaming) "AI Mode is generating list..." else "Waiting for real AI reply..."
                            stableHits = 0
                        } else {
                            needsUserAction = false
                            userActionBanner = ""
                            progressStep = 3
                            statusText = "Extracting matching ${activeLookupPart.label} models..."
                            val sig = "${payload.bullets.size}|${payload.text.length}|${payload.bullets.firstOrNull().orEmpty()}"
                            val previewParsed = DisplayComboParser.extractComboResultForPart(
                                rawText = payload.text,
                                queryModel = activeLookupModel,
                                sparePart = activeLookupPart,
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
                        progressStep = if (tick < 5) 1 else 2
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
            } else false
            if (!committed) {
                isSearching = false
                progressStep = 0
                if (!needsUserAction) {
                    errorBanner = "No matching models were extracted from AI Mode yet. Tap Open Live Page to inspect, then tap Extract Now."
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

    val masterSpec = activeResult?.let { deviceSpecs[DisplayComboEngine.normalizeModelKey(it.displayModel)] }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("display_combo_screen")
    ) {
        // Top Header Bar with Eye Icon live browser toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (showLiveWebView) showLiveWebView = false else onBackClick() },
                modifier = Modifier.testTag("display_combo_back")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Parts & Display Combo",
                        style = partsTextStyle(17f, FontWeight.Bold, colors.textPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "AUTO",
                            style = partsTextStyle(9.5f, FontWeight.Bold, colors.accent),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${selectedPart.groupTitle} • In-app AI Mode",
                    style = partsTextStyle(11.5f, color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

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
        NeoDivider()

        // Main UI + Hardened In-App WebView Host
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (showLiveWebView) 0f else 1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Search Box + Visual 10-Part Selector
                item(key = "search_and_parts") {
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
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = queryText,
                                onValueChange = { queryText = it.uppercase(Locale.US) },
                                placeholder = {
                                    Text(
                                        text = selectedPart.placeholderText(),
                                        style = partsTextStyle(13.5f, color = colors.textSecondary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    SparePartArtwork(
                                        partType = selectedPart,
                                        size = 32.dp,
                                        backingColor = if (colors.isDark) Color(0xFFEFF3F9) else Color(0xFFF3F6FB),
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (queryText.isNotEmpty()) {
                                        IconButton(onClick = { queryText = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = colors.textSecondary)
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = partsTextStyle(15f, FontWeight.SemiBold, colors.textPrimary),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Search
                                ),
                                keyboardActions = KeyboardActions(
                                    onSearch = { submitSearch(queryText, selectedPart, forceLive = false) }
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

                            // Visual Spare-Part Selector Cards (76.dp x 84.dp)
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(SparePartType.entries, key = { it.name }) { part ->
                                    val isSelected = part == selectedPart
                                    val cardBg by animateColorAsState(
                                        if (isSelected) colors.accent.copy(alpha = 0.14f) else colors.card,
                                        tween(160),
                                        label = "part_bg"
                                    )
                                    val borderCol by animateColorAsState(
                                        if (isSelected) colors.accent else colors.border,
                                        tween(160),
                                        label = "part_border"
                                    )
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedPart = part
                                            if (queryText.trim().length >= 2 && activeResult != null) {
                                                submitSearch(queryText, partOverride = part, forceLive = false)
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = cardBg,
                                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderCol),
                                        modifier = Modifier
                                            .size(width = 76.dp, height = 84.dp)
                                            .testTag("spare_part_card_${part.name}")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 4.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            SparePartArtwork(
                                                partType = part,
                                                size = 44.dp,
                                                backingColor = if (colors.isDark) Color(0xFFF1F5F9) else Color(0xFFF4F6FB)
                                            )
                                            Text(
                                                text = part.label,
                                                style = partsTextStyle(
                                                    10.5f,
                                                    if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    if (isSelected) colors.accent else colors.textPrimary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = { submitSearch(queryText, selectedPart, forceLive = false) },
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
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Find Compatible ${selectedPart.label}",
                                    style = partsTextStyle(14.5f, FontWeight.Bold, colors.onAccent)
                                )
                            }
                        }
                    }
                }

                // Real-time Progress Stepper Card
                item(key = "progress_stepper") {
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
                                    CircularProgressIndicator(strokeWidth = 2.2.dp, color = colors.accent, modifier = Modifier.size(20.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = statusText,
                                            style = partsTextStyle(13.5f, FontWeight.SemiBold, colors.textPrimary),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${activeLookupPart.groupTitle} • ${lookupElapsedSec}s",
                                            style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true)
                                        )
                                    }
                                    TextButton(onClick = { stopActiveLookup("Lookup cancelled") }) {
                                        Text("Cancel", style = partsTextStyle(12f, FontWeight.SemiBold, colors.error))
                                    }
                                }

                                // 3-step live visual stepper
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ProgressStepChip("1. AI Mode", progressStep >= 1, progressStep > 1, Modifier.weight(1f))
                                    ProgressStepChip("2. Reading", progressStep >= 2, progressStep > 2, Modifier.weight(1f))
                                    ProgressStepChip("3. Parsing", progressStep >= 3, progressStep > 3, Modifier.weight(1f))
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
                                        Text("Live Page", style = partsTextStyle(12f, FontWeight.Medium))
                                    }
                                    OutlinedButton(
                                        onClick = ::extractManuallyNow,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Extract Now", style = partsTextStyle(12f, FontWeight.Medium))
                                    }
                                }
                            }
                        }
                    }
                }

                // Error notice when auto-extraction found no valid list
                if (!errorBanner.isNullOrBlank() && !isSearching) {
                    item(key = "error_banner") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.error.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(errorBanner!!, style = partsTextStyle(12.5f, FontWeight.Medium, colors.textPrimary))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { showLiveWebView = true }) {
                                        Text("Open Live Page", style = partsTextStyle(12f, FontWeight.SemiBold))
                                    }
                                    OutlinedButton(onClick = { submitSearch(queryText, selectedPart, forceLive = true) }) {
                                        Text("Retry", style = partsTextStyle(12f, FontWeight.SemiBold))
                                    }
                                }
                            }
                        }
                    }
                }

                // Master Model Card + Matching Compatible Device Cards with real GSMArena photos
                activeResult?.let { res ->
                    item(key = "master_result") {
                        MasterCompatibilityCard(
                            result = res,
                            masterSpec = masterSpec,
                            deviceSpecs = deviceSpecs,
                            showRawExcerpt = showRawExcerpt,
                            onToggleExcerpt = { showRawExcerpt = !showRawExcerpt },
                            onCopyAll = {
                                clipboard.setText(AnnotatedString(buildShareText(res)))
                                showSnackbar("Copied matching list")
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
                                    context.startActivity(Intent.createChooser(intent, "Share ${res.displayModel} ${res.sparePart.label}"))
                                }
                            },
                            onRecheckLive = { triggerLiveLookup(res.displayModel, res.sparePart) },
                            onViewSource = { showLiveWebView = true }
                        )
                    }
                }

                // Quick examples when idle
                if (activeResult == null && !isSearching) {
                    item(key = "quick_examples") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Quick Lookup Examples",
                                style = partsTextStyle(12f, FontWeight.SemiBold, colors.textSecondary),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(QUICK_MODELS, key = { it }) { sample ->
                                    Surface(
                                        onClick = {
                                            queryText = sample
                                            submitSearch(sample, selectedPart, forceLive = false)
                                        },
                                        shape = CircleShape,
                                        color = colors.secondaryCard,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                    ) {
                                        Text(
                                            text = sample,
                                            style = partsTextStyle(12f, FontWeight.SemiBold, colors.textPrimary),
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Saved Offline History (Room Flow)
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
                                Icon(Icons.Default.History, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Saved offline (${recentEntities.size})",
                                    style = partsTextStyle(12f, FontWeight.SemiBold, colors.textSecondary, tabular = true)
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        repository.clearAll()
                                        showSnackbar("Cleared cached part lookups")
                                    }
                                }
                            ) {
                                Text("Clear", style = partsTextStyle(12f, FontWeight.Medium, colors.textSecondary))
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
                                    selectedPart = parsed.sparePart
                                    activeResult = parsed
                                    activeLookupUrl = parsed.sourceUrl.ifBlank {
                                        DisplayComboEngine.buildPartAiModeUrl(parsed.displayModel, parsed.sparePart)
                                    }
                                    showRawExcerpt = false
                                    showLiveWebView = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, top = 9.dp, bottom = 9.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SparePartArtwork(
                                    partType = parsed.sparePart,
                                    size = 40.dp,
                                    backingColor = if (colors.isDark) Color(0xFFF1F5F9) else Color(0xFFF4F6FB)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = parsed.displayModel,
                                        style = partsTextStyle(14f, FontWeight.Bold, colors.textPrimary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${parsed.sparePart.label} • ${parsed.compatibleModels.size} models • ${DisplayComboEngine.formatRelativeTime(parsed.updatedAtMs)}",
                                        style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch { repository.deleteForPart(parsed.modelKey, parsed.sparePart) }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete cached lookup",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "footer_disclaimer") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.8f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Always verify physical flex connector, IC revision, and screw mounts before fitting.",
                            style = partsTextStyle(11.5f, color = colors.textSecondary.copy(alpha = 0.85f))
                        )
                    }
                }
            }

            // Hardened In-App WebView Layer (1.dp transparent when auto-extracting, full-screen on Live View / CAPTCHA)
            Column(
                modifier = if (showLiveWebView) {
                    Modifier.fillMaxSize().background(colors.background)
                } else {
                    Modifier.size(1.dp).alpha(0f)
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
                            Icon(Icons.Default.Language, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (needsUserAction && userActionBanner.isNotBlank()) userActionBanner
                                else "Google AI Mode • ${activeLookupPart.label}",
                                style = partsTextStyle(12f, FontWeight.Medium, colors.textPrimary),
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
                                    style = partsTextStyle(11.5f, FontWeight.Bold, colors.onAccent),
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
                                if (isSearching) webProgress = webProgress.coerceAtLeast(65)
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

@Composable
private fun ProgressStepChip(
    label: String,
    active: Boolean,
    done: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val bg = when {
        done -> Color(0xFF22C55E).copy(alpha = 0.14f)
        active -> colors.accent.copy(alpha = 0.16f)
        else -> colors.secondaryCard
    }
    val fg = when {
        done -> Color(0xFF22C55E)
        active -> colors.accent
        else -> colors.textSecondary
    }
    Surface(shape = RoundedCornerShape(8.dp), color = bg, modifier = modifier) {
        Text(
            text = label,
            style = partsTextStyle(10.5f, FontWeight.SemiBold, fg, tabular = true),
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun MasterCompatibilityCard(
    result: DisplayComboResult,
    masterSpec: DeviceSpecEntity?,
    deviceSpecs: Map<String, DeviceSpecEntity?>,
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
    val statusTint = when {
        hasLiveModels -> colors.accent
        result.fromCache -> colors.textSecondary
        else -> Color(0xFFF59E0B)
    }

    val realSpecLine = remember(masterSpec, result.sparePart, result.panelSummary) {
        val parts = buildList {
            if (masterSpec != null) {
                if (masterSpec.displayInches > 0.0) {
                    add(String.format(Locale.US, "%.2f\"", masterSpec.displayInches))
                }
                val panel = masterSpec.displayPanel?.trim().orEmpty()
                if (panel.isNotBlank()) add(panel.take(24))
                if (result.sparePart == SparePartType.BATTERY) {
                    val bat = masterSpec.batteryCharging?.trim().orEmpty()
                    if (bat.isNotBlank()) add(bat.take(28))
                }
            }
            if (isEmpty() && result.panelSummary.isNotBlank()) {
                add(result.panelSummary)
            }
        }
        parts.joinToString(" • ")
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
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Master Device Hero Row with real GSMArena photo + SparePart badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DevicePhotoThumbnail(
                    imageUrl = masterSpec?.imageUrl,
                    contentDescription = result.displayModel,
                    fallbackPart = result.sparePart,
                    width = 64.dp,
                    height = 80.dp
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = result.displayModel,
                        style = partsTextStyle(18.5f, FontWeight.Bold, colors.textPrimary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = result.sparePart.groupTitle,
                        style = partsTextStyle(12f, FontWeight.SemiBold, colors.accent)
                    )
                    if (realSpecLine.isNotBlank()) {
                        Text(
                            text = realSpecLine,
                            style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = statusTint.copy(alpha = 0.14f),
                        border = BorderStroke(0.5.dp, statusTint.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = statusLabel,
                            style = partsTextStyle(10.5f, FontWeight.SemiBold, statusTint, tabular = true),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Action Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    ComboActionPill(
                        icon = Icons.Default.Refresh,
                        label = "Re-Check Live",
                        tint = colors.accent,
                        onClick = onRecheckLive,
                        modifier = Modifier.testTag("display_combo_recheck_live")
                    )
                }
                item { ComboActionPill(Icons.Default.ContentCopy, "Copy List", colors.textPrimary, onCopyAll) }
                item { ComboActionPill(Icons.Default.Share, "Share", colors.textPrimary, onShare) }
                item { ComboActionPill(Icons.Default.Language, "View Source", colors.textSecondary, onViewSource) }
            }

            NeoDivider()

            // Matching Compatible Device Cards with real GSMArena photos
            if (result.compatibleModels.isNotEmpty()) {
                Text(
                    text = "Matching Models (${result.compatibleModels.size})",
                    style = partsTextStyle(13f, FontWeight.Bold, colors.textPrimary, tabular = true)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    result.compatibleModels.forEachIndexed { idx, item ->
                        val spec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                        val confColor = when (item.confidence) {
                            ComboConfidence.DIRECT_FIT -> Color(0xFF22C55E)
                            ComboConfidence.SAME_FRAME -> colors.accent
                            ComboConfidence.VERIFY_FLEX -> Color(0xFFF59E0B)
                        }
                        val subLine = remember(spec, item.note) {
                            buildList {
                                if (spec != null && spec.displayInches > 0.0) {
                                    add(String.format(Locale.US, "%.2f\"", spec.displayInches))
                                }
                                if (item.note.isNotBlank()) add(item.note)
                            }.joinToString(" • ")
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(0.5.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCopySingle(item.name) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DevicePhotoThumbnail(
                                    imageUrl = spec?.imageUrl,
                                    contentDescription = item.name,
                                    fallbackPart = result.sparePart,
                                    width = 44.dp,
                                    height = 54.dp
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${idx + 1}. ${item.name}",
                                        style = partsTextStyle(13.5f, FontWeight.SemiBold, colors.textPrimary, tabular = true),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (subLine.isNotBlank()) {
                                        Text(
                                            text = subLine,
                                            style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true),
                                            maxLines = 1,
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
                                        style = partsTextStyle(10f, FontWeight.Bold, confColor),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "No distinct matching phone models were extracted automatically. Tap View Source or inspect the excerpt below.",
                    style = partsTextStyle(12.5f, color = colors.textSecondary)
                )
            }

            if (result.notes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accent.copy(alpha = 0.08f),
                    border = BorderStroke(0.5.dp, colors.accent.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Fitment Notes", style = partsTextStyle(12f, FontWeight.Bold, colors.accent))
                        Text(result.notes, style = partsTextStyle(12f, color = colors.textPrimary))
                    }
                }
            }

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
                        style = partsTextStyle(12f, FontWeight.SemiBold, colors.textSecondary)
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
                            style = partsTextStyle(12f, color = colors.textSecondary),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Loads real device photos using the app's existing `GsmArenaRepository` image headers + Coil caches.
 * Falls back cleanly to the active [SparePartArtwork] when no photo exists or while loading.
 */
@Composable
private fun DevicePhotoThumbnail(
    imageUrl: String?,
    contentDescription: String,
    fallbackPart: SparePartType,
    width: Dp,
    height: Dp
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val safeUrl = imageUrl?.trim()?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }

    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(11.dp))
            .background(if (colors.isDark) Color(0xFFF3F5FA) else Color(0xFFF4F6FB)),
        contentAlignment = Alignment.Center
    ) {
        if (safeUrl != null) {
            val request = remember(safeUrl) {
                ImageRequest.Builder(context)
                    .data(safeUrl)
                    .addHeader("User-Agent", GsmArenaRepository.userAgentForImageUrl(safeUrl))
                    .addHeader("Referer", GsmArenaRepository.refererForImageUrl(safeUrl))
                    .crossfade(200)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                loading = {
                    Icon(
                        imageVector = Icons.Default.Smartphone,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(width * 0.45f)
                    )
                },
                error = {
                    SparePartArtwork(partType = fallbackPart, size = minOf(width, height) * 0.85f)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        } else {
            SparePartArtwork(partType = fallbackPart, size = minOf(width, height) * 0.85f)
        }
    }
}

@Composable
private fun ComboActionPill(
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
            Text(label, style = partsTextStyle(11.5f, FontWeight.SemiBold, tint))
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
                return !DisplayComboEngine.isAllowedAutoNavigationUrl(request?.url?.toString())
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

private fun buildShareText(result: DisplayComboResult): String {
    return buildString {
        appendLine("${result.displayModel} — ${result.sparePart.groupTitle}")
        if (result.compatibleModels.isNotEmpty()) {
            appendLine()
            appendLine("Matching Models:")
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
