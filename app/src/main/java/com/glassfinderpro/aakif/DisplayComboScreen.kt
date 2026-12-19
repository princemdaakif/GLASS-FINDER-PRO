package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.view.View
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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

private val QUICK_MODELS = listOf(
    "OPPO A3X",
    "VIVO T3X",
    "REDMI NOTE 13",
    "REALME C55",
    "SAMSUNG A14 5G"
)

@Immutable
private enum class DisplayComboTab {
    SEARCH,
    HISTORY
}

@Immutable
private enum class HistoryPartFilter(val id: String, val label: String) {
    ALL("ALL", "All"),
    DISPLAY("DISPLAY", "Display"),
    TOUCH_FOLDER("TOUCH_GLASS", "Touch / Folder"),
    BATTERY("BATTERY", "Battery"),
    CC_BOARD("CC_BOARD", "CC Board"),
    MIDDLE_FRAME("MIDDLE_FRAME", "Middle Frame"),
    SIM_TRAY("SIM_TRAY", "SIM Tray"),
    RINGER("RINGER", "Ringer"),
    SPEAKER("SPEAKER", "Speaker"),
    BACK_PANEL("BACK_PANEL", "Back Panel"),
    CAMERA_GLASS("CAMERA_GLASS", "Cam Glass"),
    POWER_FLEX("POWER_FLEX", "Flex");

    fun matches(entity: DisplayComboEntity): Boolean {
        val raw = entity.partType.trim().uppercase(Locale.US)
        return when (this) {
            ALL -> true
            DISPLAY -> raw == "DISPLAY" || raw == "DISPLAY_COMBO"
            TOUCH_FOLDER -> raw == "TOUCH_GLASS"
            CC_BOARD -> raw == "CC_BOARD" || raw == "CHARGING_BOARD"
            else -> raw == id
        }
    }
}

@Immutable
private enum class CompatibleModelFilter(val label: String) {
    ALL("All"),
    MATCHING_SPECS("Matching Specs"),
    INDIA("India"),
    GLOBAL("Global"),
    AFTERMARKET("Aftermarket / Universal"),
    OEM("OEM")
}

private fun normalizeDisplayTech(panel: String?): String? {
    val p = panel?.trim()?.uppercase(Locale.US).orEmpty()
    if (p.isEmpty()) return null
    return when {
        p.contains("AMOLED") || p.contains("OLED") || p.contains("POLED") || p.contains("P-OLED") || p.contains("LTPO") -> "AMOLED"
        p.contains("IPS") || p.contains("LCD") || p.contains("TFT") || p.contains("PLS") || p.contains("LTPS") -> "LCD"
        else -> null
    }
}

private fun hasDisplaySpecMismatch(
    sparePart: SparePartType,
    masterTech: String?,
    masterInches: Double,
    itemTech: String?,
    itemInches: Double
): Boolean {
    if (sparePart != SparePartType.DISPLAY) return false
    val panelMismatch = masterTech != null && itemTech != null && masterTech != itemTech
    val sizeMismatch = masterInches > 0.0 && itemInches > 0.0 && kotlin.math.abs(itemInches - masterInches) >= 0.08
    return panelMismatch || sizeMismatch
}

private fun historyPartBadgeLabel(entity: DisplayComboEntity): String {
    val raw = entity.partType.trim().uppercase(Locale.US)
    if (raw == "TOUCH_GLASS") return "Touch / Folder"
    return SparePartType.fromStoredKey(raw).label
}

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
 * - Clean 2-tab segmented switcher: **`Search`** (zero history clutter while typing/searching)
 *   and **`History ({count})`** (complete Room-backed saved lookup history with filters & clear all).
 * - Single persistent full-size hardened in-app `WebView` (`zIndex` / `alpha` toggle, never `0.dp`
 *   and never detached on `Live Page` toggle).
 * - Fast `600ms` polling (`25s` hard timeout) with instant auto-stop on feedback toolbar or 2
 *   consecutive matching polls (`1.2s`).
 * - Real phone photos & specs fetched via the existing `GsmArenaRepository` + Room cache + Coil headers.
 */
@Composable
fun DisplayComboScreen(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit = {},
    embeddedInShell: Boolean = false,
    initialQuery: String? = null,
    initialPart: SparePartType = SparePartType.DISPLAY,
    initialLookupNonce: Int = 0
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val comboVm: DisplayComboViewModel = viewModel()
    val savedSession = remember { comboVm.sessionState.value }

    val repository = remember {
        DisplayComboRepository(AppDatabase.getDatabase(context).displayComboDao())
    }
    val gsmRepo = remember { GsmArenaRepository.getInstance(context) }
    val savedHistoryEntities by repository.observeRecent(500).collectAsStateWithLifecycle(initialValue = emptyList())

    var activeTab by remember { mutableStateOf(DisplayComboTab.SEARCH) }
    var queryText by remember { mutableStateOf(savedSession.queryText) }
    var isInputFocused by remember { mutableStateOf(false) }
    var selectedPart by remember { mutableStateOf(savedSession.selectedPart) }
    var activeResult by remember { mutableStateOf(savedSession.activeResult) }
    var activeSources by remember { mutableStateOf(savedSession.activeSources) }
    var activeLookupUrl by remember { mutableStateOf(savedSession.activeLookupUrl) }
    var activeLookupModel by remember { mutableStateOf(savedSession.activeLookupModel) }
    var activeLookupPart by remember { mutableStateOf(savedSession.activeLookupPart) }

    // Keep ViewModel session synced so tab switches (`Glass Finder <-> Spare Parts <-> Photo Tools`) preserve results in <16ms
    LaunchedEffect(queryText, selectedPart, activeResult, activeSources, activeLookupUrl, activeLookupModel, activeLookupPart) {
        comboVm.updateSession {
            it.copy(
                queryText = queryText,
                selectedPart = selectedPart,
                activeResult = activeResult,
                activeSources = activeSources,
                activeLookupUrl = activeLookupUrl,
                activeLookupModel = activeLookupModel,
                activeLookupPart = activeLookupPart
            )
        }
    }

    // History tab state
    var historyQuery by remember { mutableStateOf("") }
    var historyFilter by remember { mutableStateOf(HistoryPartFilter.ALL) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    // Real device specs & photos pre-seeded from ViewModel cache (instant repeat switch)
    val deviceSpecs = remember {
        mutableStateMapOf<String, DeviceSpecEntity?>().apply {
            putAll(comboVm.cachedDeviceSpecs)
        }
    }
    val fetchingSpecs = remember { mutableStateMapOf<String, Boolean>() }

    // Real-time progress state
    var isSearching by remember { mutableStateOf(false) }
    var progressStep by remember { mutableIntStateOf(0) } // 1=AI Mode, 2=Reading, 3=Extracting, 4=Done
    var statusText by remember { mutableStateOf("Opening AI Mode...") }
    var needsUserAction by remember { mutableStateOf(false) }
    var userActionBanner by remember { mutableStateOf("") }
    var showLiveWebView by remember { mutableStateOf(false) }
    var showRawExcerpt by remember { mutableStateOf(false) }
    var webProgress by remember { mutableIntStateOf(0) }
    var lookupStartedAtMs by remember { mutableLongStateOf(0L) }
    var lookupElapsedSec by remember { mutableIntStateOf(0) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    var webViewRef by remember { mutableStateOf<WebView?>(comboVm.getExistingWebView()) }
    var webSessionId by remember { mutableIntStateOf(0) }

    val latestShowLiveWebView by rememberUpdatedState(showLiveWebView)
    val latestIsSearching by rememberUpdatedState(isSearching)

    // Keep pooled WebView callbacks updated to current Compose state without recreating the WebView
    DisposableEffect(comboVm) {
        comboVm.updateWebCallbacks(
            isInteractive = { latestShowLiveWebView },
            onProgressChanged = { p -> webProgress = p },
            onPageStarted = { url ->
                if (latestIsSearching && url.contains("google.", ignoreCase = true)) {
                    statusText = "Connected to Google AI Mode..."
                }
            },
            onPageFinished = { _ ->
                if (latestIsSearching) webProgress = webProgress.coerceAtLeast(65)
            }
        )
        onDispose { }
    }

    // Batch Room hydration (1 SQLite query for all 10-25 cards) -> bounded Semaphore(4) live fetches
    LaunchedEffect(activeResult?.modelKey, activeResult?.compatibleModels) {
        val res = activeResult ?: return@LaunchedEffect
        val targets = buildList {
            add(res.displayModel)
            res.compatibleModels.forEach { add(it.name) }
        }.distinctBy { DisplayComboEngine.normalizeModelKey(it) }

        val uncachedTargets = targets.filter { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            key.length >= 2 && !deviceSpecs.containsKey(key)
        }
        if (uncachedTargets.isEmpty()) return@LaunchedEffect

        val batchLocal = runCatching { gsmRepo.getLocalSpecsBatch(uncachedTargets) }.getOrDefault(emptyMap())
        if (batchLocal.isNotEmpty()) {
            batchLocal.forEach { (k, spec) ->
                deviceSpecs[k] = spec
                comboVm.cachedDeviceSpecs[k] = spec
            }
        }

        val stillMissing = uncachedTargets.filter { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            key.length >= 2 && !deviceSpecs.containsKey(key) && fetchingSpecs[key] != true
        }
        if (stillMissing.isEmpty()) return@LaunchedEffect

        val semaphore = Semaphore(4)
        stillMissing.forEach { modelName ->
            val key = DisplayComboEngine.normalizeModelKey(modelName)
            fetchingSpecs[key] = true
            launch(Dispatchers.IO) {
                semaphore.withPermit {
                    try {
                        val spec = runCatching { gsmRepo.getOrFetchDeviceSpec(modelName) }.getOrNull()
                        deviceSpecs[key] = spec
                        comboVm.cachedDeviceSpecs[key] = spec
                    } finally {
                        fetchingSpecs.remove(key)
                    }
                }
            }
        }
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

    val hasInternalBackStack = showLiveWebView || activeTab == DisplayComboTab.HISTORY || activeResult != null
    BackHandler(enabled = !embeddedInShell || hasInternalBackStack) {
        when {
            showLiveWebView -> showLiveWebView = false
            activeTab == DisplayComboTab.HISTORY -> activeTab = DisplayComboTab.SEARCH
            embeddedInShell && activeResult != null -> {
                stopActiveLookup()
                activeResult = null
                activeSources = emptyList()
                errorBanner = null
                showRawExcerpt = false
            }
            else -> onBackClick()
        }
    }

    fun finalizeExtractedPayload(
        payload: AiModeExtractionPayload,
        targetModel: String,
        targetPart: SparePartType,
        url: String,
        allowPartialSave: Boolean = false,
        allowEmptyFinished: Boolean = false
    ): Boolean {
        val parsed = DisplayComboParser.extractComboResultForPart(
            rawText = payload.text,
            queryModel = targetModel,
            sparePart = targetPart,
            sourceUrl = url,
            bullets = payload.bullets,
            bulletItems = payload.bulletItems
        )
        val hasRealModels = parsed.compatibleModels.isNotEmpty()
        val hasPartCodes = parsed.partCodes.isNotEmpty()
        val isMeaningful = DisplayComboParser.isMeaningfulAnswer(payload.text, payload.bullets)

        if (!hasRealModels && !hasPartCodes && !allowEmptyFinished && (!allowPartialSave || !isMeaningful)) {
            return false
        }

        webSessionId++ // immediately stop any active poll loop & timer
        progressStep = 4
        activeResult = parsed
        activeSources = payload.sources
        isSearching = false
        needsUserAction = false
        userActionBanner = ""
        showLiveWebView = false
        activeTab = DisplayComboTab.SEARCH
        errorBanner = null
        showRawExcerpt = false
        focusManager.clearFocus()
        keyboard?.hide()

        if (hasRealModels || hasPartCodes) {
            scope.launch {
                // Never poison a good cached model list with a 0-model code-only fallback
                if (hasRealModels) {
                    repository.savePartResult(parsed)
                } else {
                    val existing = repository.getCachedForPart(targetModel, targetPart)
                    if (existing == null || existing.compatibleModels.isEmpty()) {
                        repository.savePartResult(parsed)
                    }
                }
            }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val msg = when {
                hasRealModels && hasPartCodes ->
                    "Found ${parsed.compatibleModels.size} models • ${parsed.partCodes.size} ${if (parsed.partCodes.size == 1) "code" else "codes"}"
                hasRealModels ->
                    "Found ${parsed.compatibleModels.size} matching ${targetPart.label.lowercase(Locale.US)} models"
                else ->
                    "Found OEM code ${parsed.partCodes.first()} — tap to search matches"
            }
            showSnackbar(msg)
        } else {
            showSnackbar("No verified cross-compatible ${targetPart.label.lowercase(Locale.US)} models found yet")
        }
        return true
    }

    fun triggerLiveLookup(rawModel: String, partType: SparePartType, isCodeLookup: Boolean = false) {
        val normalized = DisplayComboEngine.normalizeModelKey(rawModel)
        if (normalized.length < 2) return
        val url = if (isCodeLookup || DisplayComboParser.looksLikePartCode(normalized)) {
            DisplayComboEngine.buildCodeAiModeUrl(normalized, partType)
        } else {
            DisplayComboEngine.buildPartAiModeUrl(normalized, partType)
        }
        activeTab = DisplayComboTab.SEARCH
        activeResult = null
        activeSources = emptyList()
        showRawExcerpt = false
        focusManager.clearFocus()
        keyboard?.hide()

        activeLookupModel = normalized
        activeLookupPart = partType
        activeLookupUrl = url
        errorBanner = null
        needsUserAction = false
        userActionBanner = ""
        isSearching = true
        progressStep = 1
        statusText = if (isCodeLookup) {
            "Searching matches for code $normalized..."
        } else {
            "Opening AI Mode for ${partType.label}..."
        }
        lookupStartedAtMs = System.currentTimeMillis()
        lookupElapsedSec = 0
        webProgress = 12
        webSessionId++
        webViewRef?.loadUrl(url)
    }

    fun submitCodeLookup(code: String, partType: SparePartType) {
        val cleanCode = DisplayComboEngine.normalizeModelKey(code)
        if (cleanCode.length < 3) return
        queryText = cleanCode
        selectedPart = partType
        focusManager.clearFocus()
        keyboard?.hide()
        errorBanner = null
        activeTab = DisplayComboTab.SEARCH
        triggerLiveLookup(cleanCode, partType, isCodeLookup = true)
    }

    fun submitSearch(rawModel: String, partOverride: SparePartType = selectedPart, forceLive: Boolean = false) {
        val normalized = DisplayComboEngine.normalizeModelKey(rawModel)
        if (normalized.length < 2) {
            showSnackbar("Enter a phone model (e.g. ${partOverride.exampleHint}).")
            return
        }
        queryText = normalized
        selectedPart = partOverride
        focusManager.clearFocus()
        keyboard?.hide()
        errorBanner = null
        activeTab = DisplayComboTab.SEARCH

        scope.launch {
            if (!forceLive) {
                val cached = repository.getCachedForPart(normalized, partOverride)
                if (cached != null) {
                    stopActiveLookup()
                    activeResult = cached
                    activeSources = emptyList()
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

    var lastHandledDeepLinkNonce by remember { mutableIntStateOf(savedSession.lastHandledDeepLinkNonce) }
    LaunchedEffect(initialLookupNonce, initialQuery, initialPart) {
        val target = initialQuery?.trim().orEmpty()
        if (initialLookupNonce > 0 && initialLookupNonce != lastHandledDeepLinkNonce && target.length >= 2) {
            lastHandledDeepLinkNonce = initialLookupNonce
            comboVm.updateSession { it.copy(lastHandledDeepLinkNonce = initialLookupNonce) }
            submitSearch(target, partOverride = initialPart, forceLive = false)
        }
    }

    fun extractManuallyNow() {
        val wv = webViewRef ?: return
        val model = activeLookupModel.ifBlank { DisplayComboEngine.normalizeModelKey(queryText) }
        if (model.isBlank()) return
        val targetPart = activeLookupPart
        val liveUrl = wv.url ?: activeLookupUrl.orEmpty()
        progressStep = 3
        statusText = "Extracting from page..."
        wv.evaluateJavascript(DisplayComboEngine.buildExtractionJs()) { evalResult ->
            val payload = DisplayComboEngine.parseJsPayloadDetailed(evalResult)
            val nowMs = System.currentTimeMillis()
            val parsed = DisplayComboParser.extractComboResultForPart(
                rawText = payload.text,
                queryModel = model,
                sparePart = targetPart,
                sourceUrl = liveUrl,
                bullets = payload.bullets,
                bulletItems = payload.bulletItems,
                timestampMs = nowMs
            ).copy(fromCache = false, updatedAtMs = nowMs)

            if (parsed.compatibleModels.isNotEmpty()) {
                webSessionId++ // stop active polling loop & timer
                progressStep = 4
                activeResult = parsed
                activeSources = payload.sources
                activeLookupUrl = liveUrl
                isSearching = false
                needsUserAction = false
                userActionBanner = ""
                showLiveWebView = false
                activeTab = DisplayComboTab.SEARCH
                errorBanner = null
                showRawExcerpt = false
                focusManager.clearFocus()
                keyboard?.hide()
                scope.launch {
                    repository.savePartResult(parsed)
                }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                showSnackbar("Extracted ${parsed.compatibleModels.size} matching models")
            } else {
                // Keep Live Page open so the technician can wait/scroll without seeing stale cache
                progressStep = 0
                showSnackbar("No valid model bullets found on screen yet")
            }
        }
    }

    // Fast 600ms polling loop (hard timeout 18s):
    // Auto-stops immediately when feedback bar renders (even if 0 models matched), on noDataMessage,
    // on extracted partCodes, or after 2 identical polls (1.2s) with models.
    LaunchedEffect(webSessionId, isSearching, activeLookupUrl) {
        if (!isSearching || activeLookupUrl.isNullOrBlank()) return@LaunchedEffect
        val mySession = webSessionId
        var lastSignature = ""
        var lastBodySig = ""
        var lastPayload: AiModeExtractionPayload? = null
        var stableHits = 0
        var feedbackStableHits = 0

        delay(DisplayComboEngine.POLL_INTERVAL_MS)
        while (isSearching && mySession == webSessionId) {
            val elapsedMs = (System.currentTimeMillis() - lookupStartedAtMs).coerceAtLeast(0L)
            lookupElapsedSec = (elapsedMs / 1000L).toInt()
            if (elapsedMs >= DisplayComboEngine.HARD_TIMEOUT_MS) break

            val wv = webViewRef
            if (wv != null) {
                var evalDone = false
                var payload = AiModeExtractionPayload("loading", "", emptyList(), isStreaming = true)
                wv.evaluateJavascript(DisplayComboEngine.buildExtractionJs()) { raw ->
                    payload = DisplayComboEngine.parseJsPayloadDetailed(raw)
                    evalDone = true
                }
                var waitMs = 0L
                while (!evalDone && waitMs < 550L) {
                    delay(40L)
                    waitMs += 40L
                }
                if (mySession != webSessionId || !isSearching) break

                when {
                    payload.blocked && payload.blockReason == "consent" -> {
                        needsUserAction = true
                        showLiveWebView = true
                        userActionBanner = "Accept or continue below, then tap Extract Now."
                        statusText = "Waiting for consent..."
                        progressStep = 2
                        stableHits = 0
                        feedbackStableHits = 0
                    }
                    payload.blocked -> {
                        needsUserAction = true
                        showLiveWebView = true
                        userActionBanner = "Complete Google verification below, then tap Extract Now."
                        statusText = "Waiting for verification..."
                        progressStep = 2
                        stableHits = 0
                        feedbackStableHits = 0
                    }
                    else -> {
                        needsUserAction = false
                        userActionBanner = ""
                        val currentUrl = wv.url ?: activeLookupUrl.orEmpty()
                        val previewParsed = DisplayComboParser.extractComboResultForPart(
                            rawText = payload.text,
                            queryModel = activeLookupModel,
                            sparePart = activeLookupPart,
                            sourceUrl = currentUrl,
                            bullets = payload.bullets,
                            bulletItems = payload.bulletItems
                        )
                        val count = previewParsed.compatibleModels.size
                        val codeCount = previewParsed.partCodes.size

                        if (payload.bodySignature.isNotBlank() && payload.bodySignature == lastBodySig) {
                            feedbackStableHits++
                        } else {
                            lastBodySig = payload.bodySignature
                            feedbackStableHits = if (payload.bodySignature.isNotBlank()) 1 else 0
                        }

                        if (count >= 1 || codeCount >= 1 || payload.noDataMessage || payload.hasFeedbackBar) {
                            lastPayload = payload
                        }

                        // Gate 1: Wait until feedback toolbar appears AND text stays stable for 1 extra poll (600ms)
                        val feedbackComplete = payload.hasFeedbackBar && (
                            (feedbackStableHits >= 2) ||
                                (payload.noDataMessage && feedbackStableHits >= 1)
                            )

                        // Gate 2: Stability fallback (2 identical polls = 1.2s) when models are extracted
                        var modelsStableComplete = false
                        if (count >= 1) {
                            progressStep = 3
                            webProgress = webProgress.coerceAtLeast(88)
                            statusText = "Extracted $count models..."
                            val sig = previewParsed.compatibleModels.joinToString("|") { it.name.lowercase(Locale.US) }
                            if (sig == lastSignature) {
                                stableHits++
                            } else {
                                lastSignature = sig
                                stableHits = 1
                            }
                            modelsStableComplete = stableHits >= 2
                        } else if (codeCount >= 1) {
                            progressStep = 3
                            webProgress = webProgress.coerceAtLeast(82)
                            statusText = "Found code ${previewParsed.partCodes.first()}..."
                            stableHits = 0
                        } else {
                            stableHits = 0
                            progressStep = if (elapsedMs < 3_000L) 1 else 2
                            statusText = when {
                                payload.noDataMessage -> "Finishing reply..."
                                elapsedMs < 3_000L -> "Opening AI Mode..."
                                elapsedMs < 9_000L -> "AI Mode is generating list..."
                                else -> "Reading response..."
                            }
                            if (elapsedMs > 2_500L) {
                                webProgress = webProgress.coerceAtLeast(52)
                            }
                        }

                        if (feedbackComplete || modelsStableComplete) {
                            finalizeExtractedPayload(
                                payload = payload,
                                targetModel = activeLookupModel,
                                targetPart = activeLookupPart,
                                url = currentUrl,
                                allowPartialSave = true,
                                allowEmptyFinished = payload.hasFeedbackBar || payload.noDataMessage
                            )
                            break
                        }
                    }
                }
            }
            delay(DisplayComboEngine.POLL_INTERVAL_MS)
        }

        if (isSearching && mySession == webSessionId) {
            val fallback = lastPayload
            val committed = if (fallback != null) {
                finalizeExtractedPayload(
                    payload = fallback,
                    targetModel = activeLookupModel,
                    targetPart = activeLookupPart,
                    url = webViewRef?.url ?: activeLookupUrl.orEmpty(),
                    allowPartialSave = true,
                    allowEmptyFinished = true
                )
            } else false
            if (!committed) {
                isSearching = false
                progressStep = 0
                if (!needsUserAction) {
                    activeResult = DisplayComboResult(
                        modelKey = activeLookupModel,
                        displayModel = activeLookupModel,
                        partType = ComboPartType.fromSparePart(activeLookupPart),
                        sourceUrl = webViewRef?.url ?: activeLookupUrl.orEmpty(),
                        fromCache = false,
                        sparePart = activeLookupPart
                    )
                    errorBanner = null
                }
            }
        }
    }

    // Keep the pooled WebView alive across tab switches — only stop active loading & detach parent here;
    // DisplayComboViewModel.onCleared() destroys the WebView cleanly when the Activity finishes.
    DisposableEffect(comboVm) {
        onDispose {
            try {
                webViewRef?.stopLoading()
                comboVm.detachWebViewFromHost(webViewRef)
            } catch (_: Exception) {
            }
        }
    }

    val masterSpec = activeResult?.let { deviceSpecs[DisplayComboEngine.normalizeModelKey(it.displayModel)] }
    val normalizedInput = remember(queryText) { DisplayComboEngine.normalizeModelKey(queryText) }
    val showResultCard = !isSearching && !isInputFocused && activeResult != null &&
        normalizedInput == activeResult?.modelKey && selectedPart == activeResult?.sparePart
    val showQuickExamples = activeResult == null && !isSearching && !isInputFocused &&
        queryText.isBlank() && errorBanner.isNullOrBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .then(if (embeddedInShell) Modifier else Modifier.statusBarsPadding())
            .navigationBarsPadding()
            .imePadding()
            .testTag("display_combo_screen")
    ) {
        if (!embeddedInShell) {
            // Standalone Top Header Bar with Eye Icon live browser toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        when {
                            showLiveWebView -> showLiveWebView = false
                            activeTab == DisplayComboTab.HISTORY -> activeTab = DisplayComboTab.SEARCH
                            else -> onBackClick()
                        }
                    },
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
                        text = "${if (isSearching) activeLookupPart.groupTitle else selectedPart.groupTitle} • In-app AI Mode",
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
        }

        // Clean 2-Tab Segmented Switcher: Search | History ({savedCount}) + compact Eye toggle when embedded
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DisplayComboSegmentedTabs(
                activeTab = activeTab,
                savedCount = savedHistoryEntities.size,
                onSelectTab = { tab ->
                    showLiveWebView = false
                    if (tab == DisplayComboTab.HISTORY) {
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }
                    activeTab = tab
                },
                modifier = Modifier.weight(1f)
            )
            if (embeddedInShell) {
                IconButton(
                    onClick = { showLiveWebView = !showLiveWebView },
                    modifier = Modifier.testTag("display_combo_toggle_webview")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (showLiveWebView) colors.accent.copy(alpha = 0.16f) else colors.secondaryCard
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (showLiveWebView) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showLiveWebView) "Hide live AI page" else "Show live AI page",
                            tint = if (showLiveWebView) colors.accent else colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        NeoDivider()

        // Main Area: Single Persistent Full-Size WebView behind opaque Compose tabs (never 0.dp or detached)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Persistent WebView Layer (ALWAYS full-size in layout hierarchy)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (showLiveWebView) 2f else 0f)
                    .alpha(if (showLiveWebView) 1f else 0f)
                    .background(colors.background)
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
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = if (needsUserAction && userActionBanner.isNotBlank()) userActionBanner
                                    else "Google AI Mode • ${activeLookupPart.label}",
                                    style = partsTextStyle(12f, FontWeight.SemiBold, colors.textPrimary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!needsUserAction) {
                                    Text(
                                        text = "Ask follow-ups below, then tap Extract Now to pull all models.",
                                        style = partsTextStyle(10.5f, color = colors.textSecondary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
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

                // Lazily attach the single pooled WebView ONLY when a live lookup or Live Page view is requested
                // (ZERO WebView creation on tab open or Room cache hits!).
                val shouldMountWebView = isSearching || showLiveWebView || webViewRef != null
                if (shouldMountWebView) {
                    AndroidView(
                        factory = { ctx ->
                            comboVm.acquireOrCreateWebView(ctx).also { pooled ->
                                webViewRef = pooled
                                if (isSearching) {
                                    activeLookupUrl?.let { url -> pooled.loadUrl(url) }
                                } else if (showLiveWebView && pooled.url.isNullOrBlank()) {
                                    activeLookupUrl?.let { url -> pooled.loadUrl(url) }
                                }
                            }
                        },
                        update = { view ->
                            view.importantForAccessibility = if (showLiveWebView) {
                                View.IMPORTANT_FOR_ACCESSIBILITY_YES
                            } else {
                                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }

            // Foreground Compose UI Layer (Search / History tabs)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (showLiveWebView) 0f else 2f)
                    .alpha(if (showLiveWebView) 0f else 1f)
                    .background(colors.background)
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "display_combo_tab_content"
                ) { tab ->
                    when (tab) {
                        DisplayComboTab.SEARCH -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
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
                                                onValueChange = { next ->
                                                    val upper = next.uppercase(Locale.US)
                                                    queryText = upper
                                                    val nextNorm = DisplayComboEngine.normalizeModelKey(upper)
                                                    if (activeResult != null && nextNorm != activeResult?.modelKey) {
                                                        activeResult = null
                                                        activeSources = emptyList()
                                                        showRawExcerpt = false
                                                    }
                                                    errorBanner = null
                                                },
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
                                                    if (queryText.isNotEmpty() && !isSearching) {
                                                        IconButton(
                                                            onClick = {
                                                                queryText = ""
                                                                activeResult = null
                                                                activeSources = emptyList()
                                                                errorBanner = null
                                                                showRawExcerpt = false
                                                            }
                                                        ) {
                                                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = colors.textSecondary)
                                                        }
                                                    }
                                                },
                                                singleLine = true,
                                                enabled = !isSearching,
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
                                                    unfocusedContainerColor = colors.card,
                                                    disabledContainerColor = colors.card.copy(alpha = 0.7f),
                                                    disabledBorderColor = colors.border.copy(alpha = 0.6f)
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onFocusChanged { focusState ->
                                                        val gainedFocus = focusState.isFocused
                                                        isInputFocused = gainedFocus
                                                        if (gainedFocus && activeResult != null) {
                                                            activeResult = null
                                                            activeSources = emptyList()
                                                            errorBanner = null
                                                            showRawExcerpt = false
                                                        }
                                                    }
                                                    .testTag("display_combo_input")
                                            )

                                            // Sleek horizontal Category Icon Rail with crisp accent underline (locked while searching)
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                contentPadding = PaddingValues(horizontal = 2.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .alpha(if (isSearching) 0.55f else 1f)
                                                    .testTag("spare_part_category_rail")
                                            ) {
                                                items(SparePartType.entries, key = { it.name }, contentType = { "part_rail_item" }) { part ->
                                                    val isSelected = part == selectedPart
                                                    val labelColor by animateColorAsState(
                                                        if (isSelected) colors.accent else colors.textSecondary,
                                                        tween(160),
                                                        label = "part_label_color"
                                                    )
                                                    val chipBg by animateColorAsState(
                                                        if (isSelected) colors.accent.copy(alpha = 0.12f) else Color.Transparent,
                                                        tween(160),
                                                        label = "part_rail_bg"
                                                    )
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                        modifier = Modifier
                                                            .widthIn(min = 60.dp)
                                                            .defaultMinSize(minHeight = 64.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(chipBg)
                                                            .clickable(enabled = !isSearching) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                selectedPart = part
                                                                if (activeResult != null && activeResult?.sparePart != part) {
                                                                    activeResult = null
                                                                    activeSources = emptyList()
                                                                    errorBanner = null
                                                                    if (normalizedInput.length >= 2) {
                                                                        submitSearch(normalizedInput, partOverride = part, forceLive = false)
                                                                    }
                                                                }
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                                            .testTag("spare_part_card_${part.name}")
                                                    ) {
                                                        SparePartArtwork(
                                                            partType = part,
                                                            size = 34.dp,
                                                            backingColor = if (colors.isDark) Color(0xFFF1F5F9) else Color(0xFFF4F6FB)
                                                        )
                                                        Text(
                                                            text = part.label,
                                                            style = partsTextStyle(
                                                                10.5f,
                                                                if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                                labelColor
                                                            ),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            textAlign = TextAlign.Center
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .width(if (isSelected) 22.dp else 0.dp)
                                                                .height(2.5.dp)
                                                                .clip(CircleShape)
                                                                .background(if (isSelected) colors.accent else Color.Transparent)
                                                        )
                                                    }
                                                }
                                            }

                                            Button(
                                                onClick = { submitSearch(queryText, selectedPart, forceLive = false) },
                                                enabled = normalizedInput.length >= 2 && !isSearching,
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
                                                    text = "Find Compatible ${if (isSearching) activeLookupPart.label else selectedPart.label}",
                                                    style = partsTextStyle(14.5f, FontWeight.Bold, colors.onAccent)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Real-time Progress Stepper Card (ONLY card shown while AI Mode is running)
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
                                                    TextButton(
                                                        onClick = { stopActiveLookup("Lookup cancelled") },
                                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                    ) {
                                                        Text("Cancel", style = partsTextStyle(12f, FontWeight.SemiBold, colors.error))
                                                    }
                                                }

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
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .defaultMinSize(minHeight = 48.dp)
                                                    ) {
                                                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Live Page", style = partsTextStyle(12f, FontWeight.Medium))
                                                    }
                                                    OutlinedButton(
                                                        onClick = ::extractManuallyNow,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .defaultMinSize(minHeight = 48.dp)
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

                                // Error notice when auto-extraction timed out with no valid list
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
                                                    OutlinedButton(
                                                        onClick = { showLiveWebView = true },
                                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                    ) {
                                                        Text("Open Live Page", style = partsTextStyle(12f, FontWeight.SemiBold))
                                                    }
                                                    OutlinedButton(
                                                        onClick = { submitSearch(queryText, selectedPart, forceLive = true) },
                                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                    ) {
                                                        Text("Retry", style = partsTextStyle(12f, FontWeight.SemiBold))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Smooth 220ms crossfade into clean matching models list once auto-stopped
                                item(key = "master_result") {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = showResultCard,
                                        enter = fadeIn(tween(220)),
                                        exit = fadeOut(tween(140))
                                    ) {
                                        activeResult?.let { res ->
                                            MasterCompatibilityCard(
                                                result = res,
                                                sources = activeSources,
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
                                                        context.startActivity(
                                                            Intent.createChooser(intent, "Share ${res.displayModel} ${res.sparePart.label}")
                                                        )
                                                    }
                                                },
                                                onRecheckLive = { triggerLiveLookup(res.displayModel, res.sparePart) },
                                                onViewSource = { showLiveWebView = true },
                                                onSearchCode = { code -> submitCodeLookup(code, res.sparePart) }
                                            )
                                        }
                                    }
                                }

                                // Popular model chips ONLY when input is completely empty, unfocused, and idle
                                if (showQuickExamples) {
                                    item(key = "quick_examples") {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Try a popular model",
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
                                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                                        ) {
                                                            Text(
                                                                text = sample,
                                                                style = partsTextStyle(12f, FontWeight.SemiBold, colors.textPrimary)
                                                            )
                                                        }
                                                    }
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
                        }

                        DisplayComboTab.HISTORY -> {
                            DisplayComboHistoryTab(
                                entities = savedHistoryEntities,
                                filterQuery = historyQuery,
                                onFilterQueryChange = { historyQuery = it },
                                activeFilter = historyFilter,
                                onSelectFilter = { historyFilter = it },
                                onOpenHistoryItem = { entity ->
                                    val parsed = DisplayComboEngine.entityToResult(entity, fromCache = true)
                                    stopActiveLookup()
                                    queryText = parsed.displayModel
                                    selectedPart = parsed.sparePart
                                    activeResult = parsed
                                    activeSources = emptyList()
                                    activeLookupUrl = parsed.sourceUrl.ifBlank {
                                        DisplayComboEngine.buildPartAiModeUrl(parsed.displayModel, parsed.sparePart)
                                    }
                                    errorBanner = null
                                    showRawExcerpt = false
                                    showLiveWebView = false
                                    focusManager.clearFocus()
                                    isInputFocused = false
                                    activeTab = DisplayComboTab.SEARCH
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onDeleteEntity = { entity ->
                                    scope.launch {
                                        repository.deleteByCacheKey(entity.cacheKey)
                                    }
                                },
                                onRequestClearAll = { showClearAllDialog = true }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Clear all history?",
                    style = partsTextStyle(17f, FontWeight.Bold, colors.textPrimary)
                )
            },
            text = {
                Text(
                    text = "Remove all ${savedHistoryEntities.size} saved spare-part lookups from offline history.",
                    style = partsTextStyle(13.5f, color = colors.textSecondary, tabular = true)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        scope.launch {
                            repository.clearAll()
                            showSnackbar("Cleared saved history")
                        }
                    },
                    modifier = Modifier.testTag("history_clear_confirm")
                ) {
                    Text("Clear All", style = partsTextStyle(13.5f, FontWeight.Bold, colors.error))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel", style = partsTextStyle(13.5f, FontWeight.SemiBold, colors.textSecondary))
                }
            }
        )
    }
}

@Composable
private fun DisplayComboSegmentedTabs(
    activeTab: DisplayComboTab,
    savedCount: Int,
    onSelectTab: (DisplayComboTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        shape = CircleShape,
        color = colors.secondaryCard,
        border = BorderStroke(0.5.dp, colors.border),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentedTabPill(
                label = "Search",
                selected = activeTab == DisplayComboTab.SEARCH,
                onClick = { onSelectTab(DisplayComboTab.SEARCH) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("display_combo_tab_search")
            )
            SegmentedTabPill(
                label = "History ($savedCount)",
                selected = activeTab == DisplayComboTab.HISTORY,
                onClick = { onSelectTab(DisplayComboTab.HISTORY) },
                tabular = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("display_combo_tab_history")
            )
        }
    }
}

@Composable
private fun SegmentedTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tabular: Boolean = false
) {
    val colors = NeoTheme.colors
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accent else Color.Transparent,
        animationSpec = tween(180),
        label = "tab_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onAccent else colors.textSecondary,
        animationSpec = tween(180),
        label = "tab_fg"
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        modifier = modifier.defaultMinSize(minHeight = 44.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = partsTextStyle(
                    sizeSp = 13f,
                    weight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = fg,
                    tabular = tabular
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DisplayComboHistoryTab(
    entities: List<DisplayComboEntity>,
    filterQuery: String,
    onFilterQueryChange: (String) -> Unit,
    activeFilter: HistoryPartFilter,
    onSelectFilter: (HistoryPartFilter) -> Unit,
    onOpenHistoryItem: (DisplayComboEntity) -> Unit,
    onDeleteEntity: (DisplayComboEntity) -> Unit,
    onRequestClearAll: () -> Unit
) {
    val colors = NeoTheme.colors
    val filteredEntities = remember(entities, filterQuery, activeFilter) {
        val q = filterQuery.trim().lowercase(Locale.US)
        entities.filter { entity ->
            if (!activeFilter.matches(entity)) return@filter false
            if (q.isEmpty()) return@filter true
            val partLabel = historyPartBadgeLabel(entity).lowercase(Locale.US)
            entity.displayModel.lowercase(Locale.US).contains(q) ||
                entity.modelKey.lowercase(Locale.US).contains(q) ||
                partLabel.contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("display_combo_history_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "history_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Saved Lookups (${entities.size})",
                        style = partsTextStyle(14f, FontWeight.Bold, colors.textPrimary, tabular = true)
                    )
                }
                if (entities.isNotEmpty()) {
                    TextButton(
                        onClick = onRequestClearAll,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("history_clear_all_btn")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = colors.error, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear All", style = partsTextStyle(12.5f, FontWeight.SemiBold, colors.error))
                    }
                }
            }
        }

        if (entities.isNotEmpty()) {
            item(key = "history_search_and_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = onFilterQueryChange,
                        placeholder = {
                            Text(
                                text = "Filter history...",
                                style = partsTextStyle(13.5f, color = colors.textSecondary)
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { onFilterQueryChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear filter", tint = colors.textSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = partsTextStyle(14f, FontWeight.Medium, colors.textPrimary),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedContainerColor = colors.card,
                            unfocusedContainerColor = colors.card
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_filter_input")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(HistoryPartFilter.entries, key = { it.id }, contentType = { "history_filter_chip" }) { filter ->
                            val selected = filter == activeFilter
                            Surface(
                                onClick = { onSelectFilter(filter) },
                                shape = CircleShape,
                                color = if (selected) colors.accent.copy(alpha = 0.16f) else colors.secondaryCard,
                                border = BorderStroke(
                                    width = if (selected) 1.dp else 0.5.dp,
                                    color = if (selected) colors.accent else colors.border
                                ),
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = filter.label,
                                        style = partsTextStyle(
                                            sizeSp = 12f,
                                            weight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) colors.accent else colors.textPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filteredEntities.isEmpty()) {
            item(key = "history_empty") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.6f),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (entities.isEmpty()) "No saved history yet" else "No matching history entries",
                            style = partsTextStyle(14.5f, FontWeight.Bold, colors.textPrimary)
                        )
                        Text(
                            text = if (entities.isEmpty()) {
                                "Lookups you complete in Search are saved offline automatically."
                            } else {
                                "Try clearing the filter text or picking All parts."
                            },
                            style = partsTextStyle(12.5f, color = colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredEntities, key = { it.cacheKey }, contentType = { "history_row" }) { entity ->
                val parsed = remember(entity) { DisplayComboEngine.entityToResult(entity, fromCache = true) }
                val badgeLabel = remember(entity.partType) { historyPartBadgeLabel(entity) }
                val timeLabel = remember(entity.updatedAtMs) {
                    DisplayComboEngine.formatHistoryTimestamp(entity.updatedAtMs)
                }
                val matchCount = parsed.compatibleModels.size

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenHistoryItem(entity) }
                        .testTag("history_row_${entity.cacheKey}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SparePartArtwork(
                            partType = parsed.sparePart,
                            size = 42.dp,
                            backingColor = if (colors.isDark) Color(0xFFF1F5F9) else Color(0xFFF4F6FB)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = parsed.displayModel,
                                style = partsTextStyle(14.5f, FontWeight.Bold, colors.textPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = colors.accent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = badgeLabel,
                                        style = partsTextStyle(10.5f, FontWeight.SemiBold, colors.accent),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                                val countText = when {
                                    matchCount > 0 -> "$matchCount ${if (matchCount == 1) "model" else "models"}"
                                    parsed.partCodes.isNotEmpty() -> "${parsed.partCodes.size} ${if (parsed.partCodes.size == 1) "code" else "codes"}"
                                    else -> "0 models"
                                }
                                Text(
                                    text = "$countText • $timeLabel",
                                    style = partsTextStyle(11.5f, color = colors.textSecondary, tabular = true),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteEntity(entity) },
                            modifier = Modifier.testTag("history_delete_${entity.cacheKey}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Delete saved lookup",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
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
    sources: List<String>,
    masterSpec: DeviceSpecEntity?,
    deviceSpecs: Map<String, DeviceSpecEntity?>,
    showRawExcerpt: Boolean,
    onToggleExcerpt: () -> Unit,
    onCopyAll: () -> Unit,
    onCopySingle: (String) -> Unit,
    onShare: () -> Unit,
    onRecheckLive: () -> Unit,
    onViewSource: () -> Unit,
    onSearchCode: (String) -> Unit
) {
    val colors = NeoTheme.colors
    val hasLiveModels = !result.fromCache && result.compatibleModels.isNotEmpty()
    val statusLabel = when {
        result.fromCache -> "Cached • ${DisplayComboEngine.formatHistoryTimestamp(result.updatedAtMs)}"
        hasLiveModels -> "Live • AI Mode"
        result.partCodes.isNotEmpty() -> "Code Found"
        else -> "No Verified Matches"
    }
    val statusTint = when {
        hasLiveModels || result.partCodes.isNotEmpty() -> colors.accent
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

            // 4 compact actions fitting cleanly inside card width (no horizontal clipping)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ComboActionPill(
                    icon = Icons.Default.ContentCopy,
                    label = "Copy",
                    tint = colors.textPrimary,
                    onClick = onCopyAll,
                    modifier = Modifier.weight(1f)
                )
                ComboActionPill(
                    icon = Icons.Default.Refresh,
                    label = "Re-Check",
                    tint = colors.accent,
                    onClick = onRecheckLive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("display_combo_recheck_live")
                )
                ComboActionPill(
                    icon = Icons.Default.Share,
                    label = "Share",
                    tint = colors.textPrimary,
                    onClick = onShare,
                    modifier = Modifier.weight(1f)
                )
                ComboActionPill(
                    icon = Icons.Default.Language,
                    label = "Source",
                    tint = colors.textSecondary,
                    onClick = onViewSource,
                    modifier = Modifier.weight(1f)
                )
            }

            NeoDivider()

            // Tappable OEM Part Code Chips (2-step lookup: e.g. Code: BB50 • Find Matches)
            if (result.partCodes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Part Codes (${result.partCodes.size})",
                        style = partsTextStyle(12.5f, FontWeight.Bold, colors.textPrimary, tabular = true)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(result.partCodes, key = { it }, contentType = { "part_code_chip" }) { code ->
                            Surface(
                                onClick = { onSearchCode(code) },
                                shape = CircleShape,
                                color = colors.accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("part_code_chip_$code")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Code: $code • Find Matches",
                                        style = partsTextStyle(12f, FontWeight.Bold, colors.accent, tabular = true)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Matching Compatible Devices: Market/Fit Filter Chips + 3-Column Phone-Photo Grid
            if (result.compatibleModels.isNotEmpty()) {
                val masterInches = masterSpec?.displayInches ?: 0.0
                val masterTech = remember(masterSpec?.displayPanel) {
                    normalizeDisplayTech(masterSpec?.displayPanel)
                }
                val amberWarningColor = Color(0xFFF59E0B)

                val filterCounts by remember(result.compatibleModels, result.sparePart, deviceSpecs, masterTech, masterInches) {
                    derivedStateOf {
                        val matchingSpecsCount = if (result.sparePart == SparePartType.DISPLAY) {
                            result.compatibleModels.count { item ->
                                val spec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                                val itemTech = normalizeDisplayTech(spec?.displayPanel)
                                val itemInches = spec?.displayInches ?: 0.0
                                !hasDisplaySpecMismatch(result.sparePart, masterTech, masterInches, itemTech, itemInches)
                            }
                        } else {
                            result.compatibleModels.size
                        }
                        val mismatchCount = result.compatibleModels.size - matchingSpecsCount
                        val india = result.compatibleModels.count { it.marketTag.equals("India", ignoreCase = true) }
                        val global = result.compatibleModels.count { it.marketTag.equals("Global", ignoreCase = true) }
                        val aftermarket = result.compatibleModels.count {
                            it.fitTag?.contains("Aftermarket", ignoreCase = true) == true ||
                                it.fitTag?.contains("Universal", ignoreCase = true) == true ||
                                it.fitTag?.contains("Without-Frame", ignoreCase = true) == true
                        }
                        val oem = result.compatibleModels.count { it.fitTag.equals("OEM", ignoreCase = true) }
                        buildList {
                            add(Triple(CompatibleModelFilter.ALL, "All (${result.compatibleModels.size})", true))
                            if (result.sparePart == SparePartType.DISPLAY && mismatchCount > 0) {
                                add(Triple(CompatibleModelFilter.MATCHING_SPECS, "Matching Specs ($matchingSpecsCount)", true))
                            }
                            if (india > 0) add(Triple(CompatibleModelFilter.INDIA, "India ($india)", true))
                            if (global > 0) add(Triple(CompatibleModelFilter.GLOBAL, "Global ($global)", true))
                            if (aftermarket > 0) add(Triple(CompatibleModelFilter.AFTERMARKET, "Aftermarket / Universal", true))
                            if (oem > 0) add(Triple(CompatibleModelFilter.OEM, "OEM", true))
                        }
                    }
                }

                var activeFilter by remember(result.modelKey, result.sparePart, result.compatibleModels.size, result.updatedAtMs) {
                    mutableStateOf(CompatibleModelFilter.ALL)
                }
                var activeVariantNoteItem by remember { mutableStateOf<CompatibleComboModel?>(null) }

                val filteredModels by remember(result.compatibleModels, activeFilter, result.sparePart, deviceSpecs, masterTech, masterInches) {
                    derivedStateOf {
                        when (activeFilter) {
                            CompatibleModelFilter.ALL -> result.compatibleModels
                            CompatibleModelFilter.MATCHING_SPECS -> result.compatibleModels.filter { item ->
                                val spec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                                val itemTech = normalizeDisplayTech(spec?.displayPanel)
                                val itemInches = spec?.displayInches ?: 0.0
                                !hasDisplaySpecMismatch(result.sparePart, masterTech, masterInches, itemTech, itemInches)
                            }
                            CompatibleModelFilter.INDIA -> result.compatibleModels.filter {
                                it.marketTag.equals("India", ignoreCase = true)
                            }
                            CompatibleModelFilter.GLOBAL -> result.compatibleModels.filter {
                                it.marketTag.equals("Global", ignoreCase = true)
                            }
                            CompatibleModelFilter.AFTERMARKET -> result.compatibleModels.filter {
                                it.fitTag?.contains("Aftermarket", ignoreCase = true) == true ||
                                    it.fitTag?.contains("Universal", ignoreCase = true) == true ||
                                    it.fitTag?.contains("Without-Frame", ignoreCase = true) == true
                            }
                            CompatibleModelFilter.OEM -> result.compatibleModels.filter {
                                it.fitTag.equals("OEM", ignoreCase = true)
                            }
                        }
                    }
                }

                val headerCountText = if (activeFilter == CompatibleModelFilter.ALL) {
                    "Matching Models (${result.compatibleModels.size})"
                } else {
                    "Matching Models (${filteredModels.size} of ${result.compatibleModels.size})"
                }
                Text(
                    text = headerCountText,
                    style = partsTextStyle(13f, FontWeight.Bold, colors.textPrimary, tabular = true)
                )

                val availableChips = filterCounts

                if (availableChips.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compatible_models_filter_chips")
                    ) {
                        items(availableChips, key = { it.first.name }, contentType = { "model_filter_chip" }) { (filter, chipLabel, _) ->
                            val isSelected = activeFilter == filter
                            Surface(
                                onClick = { activeFilter = filter },
                                shape = CircleShape,
                                color = if (isSelected) colors.accent.copy(alpha = 0.16f) else colors.secondaryCard,
                                border = BorderStroke(
                                    width = if (isSelected) 1.dp else 0.5.dp,
                                    color = if (isSelected) colors.accent else colors.border
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("model_filter_chip_${filter.name}")
                            ) {
                                Text(
                                    text = chipLabel,
                                    style = partsTextStyle(
                                        11f,
                                        if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        if (isSelected) colors.accent else colors.textSecondary,
                                        tabular = true
                                    ),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                val rows = remember(filteredModels) {
                    filteredModels.chunked(3)
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("compatible_models_3col_grid")
                ) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { item ->
                                val spec = deviceSpecs[DisplayComboEngine.normalizeModelKey(item.name)]
                                val isConfirmedSameCode = item.confidence == ComboConfidence.SAME_CODE
                                val itemInches = spec?.displayInches ?: 0.0
                                val itemTech = normalizeDisplayTech(spec?.displayPanel)
                                val hasDisplayPanelMismatch = result.sparePart == SparePartType.DISPLAY &&
                                    masterTech != null &&
                                    itemTech != null &&
                                    masterTech != itemTech
                                val hasDisplaySizeMismatch = result.sparePart == SparePartType.DISPLAY &&
                                    masterInches > 0.0 &&
                                    itemInches > 0.0 &&
                                    kotlin.math.abs(itemInches - masterInches) >= 0.08
                                val hasAnySpecMismatch = hasDisplayPanelMismatch || hasDisplaySizeMismatch
                                val panelMismatchLabel = if (hasDisplayPanelMismatch) {
                                    "$itemTech ≠ $masterTech"
                                } else {
                                    null
                                }
                                val sizeLabel = remember(spec, hasDisplaySizeMismatch, masterInches) {
                                    if (itemInches > 0.0) {
                                        if (hasDisplaySizeMismatch) {
                                            String.format(Locale.US, "%.2f\" ≠ %.2f\"", itemInches, masterInches)
                                        } else {
                                            String.format(Locale.US, "%.2f\"", itemInches)
                                        }
                                    } else {
                                        null
                                    }
                                }

                                val fitBadgeText = remember(item.fitTag) {
                                    when {
                                        item.fitTag?.contains("Without-Frame", ignoreCase = true) == true -> "No-Frame"
                                        item.fitTag?.contains("Universal", ignoreCase = true) == true -> "Universal"
                                        item.fitTag.equals("OEM", ignoreCase = true) -> "OEM"
                                        else -> null
                                    }
                                }

                                val borderColor = when {
                                    hasAnySpecMismatch -> amberWarningColor.copy(alpha = 0.60f)
                                    isConfirmedSameCode -> Color(0xFF22C55E).copy(alpha = 0.45f)
                                    else -> colors.border
                                }

                                Surface(
                                    onClick = { onCopySingle(item.name) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.secondaryCard,
                                    border = BorderStroke(
                                        width = if (hasAnySpecMismatch || isConfirmedSameCode) 1.dp else 0.5.dp,
                                        color = borderColor
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        DevicePhotoThumbnail(
                                            imageUrl = spec?.imageUrl,
                                            contentDescription = item.name,
                                            fallbackPart = result.sparePart,
                                            width = 52.dp,
                                            height = 66.dp
                                        )
                                        Text(
                                            text = item.name,
                                            style = partsTextStyle(11f, FontWeight.SemiBold, colors.textPrimary),
                                            maxLines = 2,
                                            minLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                        if (panelMismatchLabel != null) {
                                            Surface(
                                                shape = CircleShape,
                                                color = amberWarningColor.copy(alpha = 0.16f),
                                                modifier = Modifier.testTag("panel_mismatch_badge_${DisplayComboEngine.normalizeModelKey(item.name)}")
                                            ) {
                                                Text(
                                                    text = panelMismatchLabel,
                                                    style = partsTextStyle(9f, FontWeight.Bold, amberWarningColor),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (sizeLabel != null) {
                                            Text(
                                                text = sizeLabel,
                                                style = partsTextStyle(
                                                    if (hasDisplaySizeMismatch) 9.5f else 10f,
                                                    if (hasDisplaySizeMismatch) FontWeight.Bold else FontWeight.Medium,
                                                    if (hasDisplaySizeMismatch) amberWarningColor else colors.textSecondary,
                                                    tabular = true
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        // Subtle real tags extracted from AI Mode (Market + Fitment)
                                        if (!item.marketTag.isNullOrBlank() || fitBadgeText != null) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (!item.marketTag.isNullOrBlank()) {
                                                    val marketTint = if (item.marketTag.equals("India", ignoreCase = true)) {
                                                        colors.accent
                                                    } else {
                                                        colors.textSecondary
                                                    }
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = marketTint.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = item.marketTag,
                                                            style = partsTextStyle(9f, FontWeight.Bold, marketTint),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                if (fitBadgeText != null) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = colors.border.copy(alpha = 0.35f)
                                                    ) {
                                                        Text(
                                                            text = fitBadgeText,
                                                            style = partsTextStyle(9f, FontWeight.SemiBold, colors.textPrimary),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        val confColor = if (isConfirmedSameCode) Color(0xFF22C55E) else colors.textSecondary
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = confColor.copy(alpha = if (isConfirmedSameCode) 0.14f else 0.10f)
                                            ) {
                                                Text(
                                                    text = if (isConfirmedSameCode) "Same Code" else "Verify Flex",
                                                    style = partsTextStyle(9.5f, FontWeight.Bold, confColor),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                                )
                                            }
                                            if (!item.variantNote.isNullOrBlank()) {
                                                Surface(
                                                    onClick = { activeVariantNoteItem = item },
                                                    shape = CircleShape,
                                                    color = amberWarningColor.copy(alpha = 0.16f),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("variant_note_btn_${DisplayComboEngine.normalizeModelKey(item.name)}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Info,
                                                        contentDescription = "Variant note: ${item.variantNote}",
                                                        tint = amberWarningColor,
                                                        modifier = Modifier
                                                            .padding(3.dp)
                                                            .size(12.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                activeVariantNoteItem?.let { noteItem ->
                    AlertDialog(
                        onDismissRequest = { activeVariantNoteItem = null },
                        containerColor = colors.card,
                        title = {
                            Text(
                                text = noteItem.name,
                                style = partsTextStyle(15f, FontWeight.Bold, colors.textPrimary)
                            )
                        },
                        text = {
                            Text(
                                text = noteItem.variantNote.orEmpty(),
                                style = partsTextStyle(13f, color = colors.textSecondary)
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { activeVariantNoteItem = null }) {
                                Text("Got it", style = partsTextStyle(13f, FontWeight.SemiBold, colors.accent))
                            }
                        }
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(0.5.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "No verified cross-compatible ${result.sparePart.label.lowercase(Locale.US)} models found yet",
                            style = partsTextStyle(13f, FontWeight.SemiBold, colors.textPrimary)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRecheckLive,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Re-Check", style = partsTextStyle(12f, FontWeight.SemiBold))
                            }
                            OutlinedButton(
                                onClick = onViewSource,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Live Page", style = partsTextStyle(12f, FontWeight.SemiBold))
                            }
                        }
                    }
                }
            }

            if (sources.isNotEmpty()) {
                Text(
                    text = "Sources: ${sources.take(4).joinToString(" • ")}",
                    style = partsTextStyle(11f, color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                        .defaultMinSize(minHeight = 48.dp)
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
                    .size(160, 200)
                    .addHeader("User-Agent", GsmArenaRepository.userAgentForImageUrl(safeUrl))
                    .addHeader("Referer", GsmArenaRepository.refererForImageUrl(safeUrl))
                    .crossfade(120)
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
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryCard,
        border = BorderStroke(0.5.dp, colors.border),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = partsTextStyle(10.5f, FontWeight.SemiBold, tint),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
