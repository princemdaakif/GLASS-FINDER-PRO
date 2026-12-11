package com.glassfinderpro.aakif

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val meiboViewModel: MeiboViewModel by viewModels()
    private val neMinuteViewModel: NEMinuteViewModel by viewModels()
    private val aiResponseViewModel: AiResponseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val themePreferences by lazy { ThemePreferences(applicationContext) }
        val pinnedStorage by lazy { PinnedGlassStorage(applicationContext) }
        val database by lazy { AppDatabase.getDatabase(applicationContext) }
        val gsmArenaRepository by lazy { GsmArenaRepository.getInstance(applicationContext) }

        setContent {
            val scope = rememberCoroutineScope()
            val haptic = LocalHapticFeedback.current
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current

            // Zero-flash synchronous initial theme/accent snapshot, kept synced with DataStore
            val initialUiConfig = remember { themePreferences.getInitialUiConfig() }
            val appUiConfig by themePreferences.appUiConfigFlow.collectAsStateWithLifecycle(initialValue = initialUiConfig)
            val noSearchHistory by themePreferences.noSearchHistory.collectAsState(initial = false)

            // Live 90Hz/120Hz High Refresh Rate switching
            LaunchedEffect(appUiConfig.highRefreshRate) {
                try {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                        val display = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                            display
                        } else {
                            @Suppress("DEPRECATION")
                            windowManager.defaultDisplay
                        }
                        if (appUiConfig.highRefreshRate) {
                            display?.supportedModes?.maxByOrNull { it.refreshRate }?.let { mode ->
                                window.attributes = window.attributes.apply {
                                    preferredDisplayModeId = mode.modeId
                                }
                            }
                        } else {
                            window.attributes = window.attributes.apply {
                                preferredDisplayModeId = 0
                            }
                        }
                    }
                } catch (_: Throwable) {}
            }

            // Copy & Share preferences
            val includeDetailsShare by themePreferences.includeDetailsShare.collectAsState(initial = false)
            val shareMethod by themePreferences.shareMethod.collectAsState(initial = "whatsapp")
            val shareAllSeparator by themePreferences.shareAllSeparator.collectAsState(initial = "blank")

            // Scanner preferences
            val autoSearchAfterScan by themePreferences.autoSearchAfterScan.collectAsState(initial = false)
            val scannerFlashlight by themePreferences.scannerFlashlight.collectAsState(initial = false)
            val scannerFeedback by themePreferences.scannerFeedback.collectAsState(initial = true)
            val saveScanHistory by themePreferences.saveScanHistory.collectAsState(initial = true)

            // Offline & App lock preferences
            val showOfflineIndicator by themePreferences.showOfflineIndicator.collectAsState(initial = true)
            val appLockEnabled by themePreferences.appLockEnabled.collectAsState(initial = false)
            val appLockPin by themePreferences.appLockPin.collectAsState(initial = "")
            val voiceSearchEnabled by themePreferences.voiceSearchEnabled.collectAsState(initial = true)

            // Non-blocking SQLite open & recent search collection off Frame 1
            val recentSearches by produceState<List<RecentSearch>>(initialValue = emptyList(), database) {
                val dao = withContext(Dispatchers.IO) { database.searchDao() }
                dao.getRecentSearches().collect { value = it }
            }
            val pinnedItems by pinnedStorage.pinnedItems.collectAsStateWithLifecycle(initialValue = emptyList())
            val pinnedIds by pinnedStorage.pinnedIds.collectAsStateWithLifecycle(initialValue = emptySet())
            val recentScans by themePreferences.scanHistory.collectAsStateWithLifecycle(initialValue = emptyList())
            val aiModelPref by themePreferences.aiModelPreference.collectAsStateWithLifecycle(initialValue = AiModelPreference.AUTO)
            val aiAutoFetchOnTab by themePreferences.aiAutoFetchOnTab.collectAsStateWithLifecycle(initialValue = true)

            LaunchedEffect(aiModelPref) {
                aiResponseViewModel.setModelPreference(aiModelPref)
            }

            val reduceAnimations = appUiConfig.animationsDisabled

            val designConfig = remember(appUiConfig) {
                AppDesignConfig(
                    cardStyle = appUiConfig.cardStyle,
                    cornerRadiusDp = appUiConfig.cornerRadiusDp,
                    fontSize = appUiConfig.fontSize,
                    isCompact = appUiConfig.isCompact,
                    reduceAnimations = appUiConfig.animationsDisabled,
                    smoothAnimations = appUiConfig.smoothAnimations
                )
            }

            MyApplicationTheme(
                themeMode = appUiConfig.themeMode,
                accentColor = appUiConfig.accentColor,
                designConfig = designConfig,
                uiConfig = appUiConfig
            ) {
                // Dynamically sync status/navigation bar icon brightness to active Light/Dark theme
                val view = LocalView.current
                val isDarkTheme = NeoTheme.colors.isDark
                if (!view.isInEditMode) {
                    SideEffect {
                        val window = (view.context as? Activity)?.window
                        if (window != null) {
                            WindowCompat.getInsetsController(window, view).apply {
                                isAppearanceLightStatusBars = !isDarkTheme
                                isAppearanceLightNavigationBars = !isDarkTheme
                            }
                        }
                    }
                }

                val isOnline by checkConnectionState()
                var wasOffline by remember { mutableStateOf(false) }

                var isAppUnlocked by remember(appLockEnabled) { mutableStateOf(!appLockEnabled) }

                val hasSeenTips by themePreferences.hasSeenTips.collectAsState(initial = true)
                val autoBackgroundUpdate by themePreferences.autoBackgroundUpdate.collectAsStateWithLifecycle(initialValue = false)
                val bgUpdateRelease by AppUpdateManager.activeRelease.collectAsStateWithLifecycle()
                val bgDownloadState by AppUpdateManager.downloadState.collectAsStateWithLifecycle()
                val bgInstallState by AppUpdateManager.installState.collectAsStateWithLifecycle()
                val isUpdateMinimized by AppUpdateManager.isMinimizedToBackground.collectAsStateWithLifecycle()
                var showFirstTimeTipsDialog by remember { mutableStateOf(false) }
                var pendingUpdateRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }
                var dismissedUpdateVersionThisSession by remember { mutableStateOf<String?>(null) }
                val activityLifecycleOwner = LocalLifecycleOwner.current

                fun handleDiscoveredRelease(release: AppReleaseInfo) {
                    if (AppUpdateManager.isUpdateWorkActive()) return
                    if (autoBackgroundUpdate && AppUpdateManager.canInstallUnknownApps(applicationContext)) {
                        AppUpdateManager.startBackgroundDownloadAndInstall(
                            context = applicationContext,
                            release = release,
                            minimized = true
                        )
                    } else if (dismissedUpdateVersionThisSession != release.versionName) {
                        pendingUpdateRelease = release
                    }
                }

                LaunchedEffect(hasSeenTips) {
                    if (!hasSeenTips) {
                        showFirstTimeTipsDialog = true
                    }
                }

                // Staged post-frame background initialization: let Frame 1 & cached catalog render first
                LaunchedEffect(Unit) {
                    delay(400L)
                    val appCtx = applicationContext
                    val startupExceptionHandler = CoroutineExceptionHandler { _, _ -> }
                    launch(Dispatchers.IO + startupExceptionHandler) {
                        try {
                            OnDeviceAiModelManager.initStatusOnceAsync(appCtx)
                        } catch (_: Throwable) {}
                    }
                    launch(Dispatchers.IO + startupExceptionHandler) {
                        try {
                            AppUpdateManager.cleanupOldApksAsync(appCtx)
                        } catch (_: Throwable) {}
                    }
                    launch(Dispatchers.IO + startupExceptionHandler) {
                        try {
                            SmartQueryEngine.warmPublicAliasesInBackground(appCtx)
                        } catch (_: Throwable) {}
                    }
                    launch(Dispatchers.IO + startupExceptionHandler) {
                        try {
                            when (val res = AppUpdateManager.checkForUpdate(
                                context = appCtx,
                                themePreferences = themePreferences,
                                force = false
                            )) {
                                is UpdateCheckResult.UpdateAvailable -> {
                                    withContext(Dispatchers.Main) {
                                        handleDiscoveredRelease(res.release)
                                    }
                                }
                                else -> Unit
                            }
                        } catch (_: Throwable) {}
                    }
                }

                // Also check on ON_RESUME (unrestricted, guarded by AtomicBoolean + ETag 304)
                DisposableEffect(activityLifecycleOwner, autoBackgroundUpdate) {
                    val resumeHandler = CoroutineExceptionHandler { _, _ -> }
                    var hasResumedOnce = false
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            if (hasResumedOnce) {
                                scope.launch(Dispatchers.IO + resumeHandler) {
                                    try {
                                        when (val res = AppUpdateManager.checkForUpdate(
                                            context = applicationContext,
                                            themePreferences = themePreferences,
                                            force = false
                                        )) {
                                            is UpdateCheckResult.UpdateAvailable -> {
                                                withContext(Dispatchers.Main) {
                                                    handleDiscoveredRelease(res.release)
                                                }
                                            }
                                            else -> Unit
                                        }
                                    } catch (_: Throwable) {}
                                }
                            } else {
                                hasResumedOnce = true
                            }
                        }
                    }
                    activityLifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        activityLifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                // Auto-refresh data when connection returns
                LaunchedEffect(isOnline) {
                    if (wasOffline && isOnline) {
                        meiboViewModel.refresh()
                        neMinuteViewModel.refresh()
                    }
                    wasOffline = !isOnline
                }

                val snackbarHostState = remember { SnackbarHostState() }
                var currentTab by remember { mutableStateOf(0) }
                var showSettings by remember { mutableStateOf(false) }
                var settingsInitialPage by remember { mutableStateOf(SettingsPage.HOME) }
                var showToolsMenu by remember { mutableStateOf(false) }
                var activeTool by remember { mutableStateOf<AppToolId?>(null) }
                var meiboSearchText by remember { mutableStateOf("") }
                var neMinuteSearchText by remember { mutableStateOf("") }
                var debounceJob by remember { mutableStateOf<Job?>(null) }

                // Live GSMArena + Offline Room Autocomplete Dropdown states
                var autocompleteSuggestions by remember { mutableStateOf<List<AutocompletePhoneItem>>(emptyList()) }
                var isLiveAutocompleteLoading by remember { mutableStateOf(false) }
                var showAutocompleteDropdown by remember { mutableStateOf(false) }
                var autocompleteJob by remember { mutableStateOf<Job?>(null) }

                // Lazy deferred seeding of 250+ offline GSMArena smartphones after Frame 1
                LaunchedEffect(Unit) {
                    delay(450L)
                    withContext(Dispatchers.IO) {
                        gsmArenaRepository.ensureOfflineDbSeeded()
                    }
                }

                // Google Lens Scanner States
                var waitingForScan by remember { mutableStateOf(false) }
                var waitingForScanTab by remember { mutableStateOf(0) }
                var lastClipboardText by remember { mutableStateOf("") }
                var currentLensPhotoUri by remember { mutableStateOf<Uri?>(null) }
                var lastDetectedOcrText by remember { mutableStateOf("") }

                // Unified Smart Scanner Studio States
                var showSmartScanner by remember { mutableStateOf(false) }
                var smartScannerInitialMode by remember { mutableStateOf(SmartScannerMode.AUTO) }
                var showManualImeiDialog by remember { mutableStateOf(false) }
                var isImeiLoading by remember { mutableStateOf(false) }
                var loadingImeiNumber by remember { mutableStateOf("") }
                var phonecheckResult by remember { mutableStateOf<PhonecheckResult?>(null) }

                fun executeMeiboSearch(query: String) {
                    val q = query.trim()
                    if (q.isNotEmpty()) {
                        meiboSearchText = q
                        neMinuteSearchText = q
                        meiboViewModel.searchWithQuery(q)
                        neMinuteViewModel.searchWithQuery(q)

                        if (!noSearchHistory) {
                            scope.launch(Dispatchers.IO) {
                                try {
                                    database.searchDao().recordSearch(q)
                                } catch (_: Exception) {}
                            }
                        }
                    }
                }

                fun executeNEMinuteSearch(query: String) {
                    val q = query.trim()
                    if (q.isNotEmpty()) {
                        meiboSearchText = q
                        neMinuteSearchText = q
                        meiboViewModel.searchWithQuery(q)
                        neMinuteViewModel.searchWithQuery(q)

                        if (!noSearchHistory) {
                            scope.launch(Dispatchers.IO) {
                                try {
                                    database.searchDao().recordSearch(q)
                                } catch (_: Exception) {}
                            }
                        }
                    }
                }

                fun executeAiResponseSearch(query: String, bypassCache: Boolean = false) {
                    val q = query.trim()
                    if (q.isNotEmpty()) {
                        meiboSearchText = q
                        neMinuteSearchText = q
                        meiboViewModel.searchWithQuery(q)
                        neMinuteViewModel.searchWithQuery(q)
                        aiResponseViewModel.searchWithQuery(q, bypassCache = bypassCache, preferenceOverride = aiModelPref)

                        if (!noSearchHistory) {
                            scope.launch(Dispatchers.IO) {
                                try {
                                    database.searchDao().recordSearch(q)
                                } catch (_: Exception) {}
                            }
                        }
                    }
                }

                fun executeSearchForCurrentTab(query: String) {
                    showAutocompleteDropdown = false
                    autocompleteJob?.cancel()
                    isLiveAutocompleteLoading = false
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    when (currentTab) {
                        0 -> executeMeiboSearch(query)
                        1 -> executeNEMinuteSearch(query)
                        else -> executeAiResponseSearch(query)
                    }
                }

                fun handleAutocompleteSelected(item: AutocompletePhoneItem) {
                    showAutocompleteDropdown = false
                    autocompleteJob?.cancel()
                    isLiveAutocompleteLoading = false
                    focusManager.clearFocus()
                    keyboardController?.hide()

                    val q = item.model.trim()
                    if (q.isEmpty()) return
                    meiboSearchText = q
                    neMinuteSearchText = q
                    meiboViewModel.searchWithQuery(q)
                    neMinuteViewModel.searchWithQuery(q)
                    aiResponseViewModel.searchWithAutocompleteItem(item)

                    if (!noSearchHistory) {
                        scope.launch(Dispatchers.IO) {
                            try {
                                database.searchDao().recordSearch(q)
                            } catch (_: Exception) {}
                        }
                    }
                }

                // Auto-load AI Response when switching to AI Response tab with an active search query
                LaunchedEffect(currentTab, aiAutoFetchOnTab, aiModelPref) {
                    if (currentTab == 2 && aiAutoFetchOnTab) {
                        val activeQ = meiboSearchText.trim()
                        if (activeQ.isNotEmpty()) {
                            aiResponseViewModel.searchWithQuery(activeQ, preferenceOverride = aiModelPref)
                        }
                    }
                }

                fun handleValidImei(imei: String) {
                    showSmartScanner = false
                    showManualImeiDialog = false
                    isImeiLoading = true
                    loadingImeiNumber = imei

                    scope.launch {
                        val result = fetchPhonecheckReport(imei)
                        isImeiLoading = false

                        if (saveScanHistory) {
                            themePreferences.addScanHistoryRecord(
                                ScanHistoryRecord(
                                    imei = imei,
                                    make = result.make,
                                    model = result.model,
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                        }

                        if (autoSearchAfterScan && !result.model.isNullOrBlank()) {
                            executeSearchForCurrentTab(result.model)
                        } else {
                            phonecheckResult = result
                        }
                    }
                }

                val context = LocalContext.current
                var didYouMeanSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }

                val voiceSearchState = remember {
                    VoiceSearchState(
                        context = context,
                        onFinalHypotheses = { hypotheses ->
                            val currentCatalog: Collection<String> = if (currentTab == 0) {
                                (meiboViewModel.indexedModels + meiboViewModel.products.value.flatMap { it.mobiles } + listOf("V70Elite", "X300 Pro", "V40 Pro", "Reno 12", "GT 6", "S24 Ultra", "Note 13", "Y200", "F27 Pro")).toSet()
                            } else {
                                (neMinuteViewModel.indexedDevices + neMinuteViewModel.items.value.flatMap { it.deviceGroups.flatMap { g -> g.devices } } + listOf("V70Elite", "X300 Pro", "V40 Pro", "Reno 12", "GT 6", "S24 Ultra", "Note 13", "Y200", "F27 Pro")).toSet()
                            }

                            val aliasModels = SmartQueryEngine.getKnownAliasModelsSnapshot()
                            val codeModels = ModelCodeMapper.getKnownMarketingNamesSnapshot()

                            when (
                                val matchResult = VoiceSearchHelper.resolveBestHypothesis(
                                    hypotheses = hypotheses,
                                    catalogModels = currentCatalog,
                                    aliasModels = aliasModels,
                                    codeModels = codeModels
                                )
                            ) {
                                is VoiceMatchResult.StrongMatch -> {
                                    didYouMeanSuggestions = matchResult.alternatives
                                    executeSearchForCurrentTab(matchResult.matchedModel)
                                }
                                is VoiceMatchResult.CloseMatches -> {
                                    didYouMeanSuggestions = matchResult.suggestions
                                    executeSearchForCurrentTab(matchResult.bestModel)
                                }
                                is VoiceMatchResult.NoMatch -> {
                                    didYouMeanSuggestions = matchResult.alternatives
                                    executeSearchForCurrentTab(matchResult.cleanedQuery)
                                }
                            }
                        },
                        onError = { errMessage ->
                            scope.launch {
                                snackbarHostState.showSnackbar(errMessage)
                            }
                        }
                    )
                }

                DisposableEffect(Unit) {
                    onDispose {
                        voiceSearchState.destroy()
                    }
                }

                val takeLensPhotoLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.TakePicture()
                ) { isSuccess ->
                    if (isSuccess && currentLensPhotoUri != null) {
                        val photoUri = currentLensPhotoUri!!
                        GoogleLensHelper.extractTextFromPhoto(context, photoUri) { detectedText ->
                            if (detectedText.isNotBlank()) {
                                val cleaned = GoogleLensHelper.cleanLensText(detectedText)
                                if (cleaned.isNotBlank()) {
                                    lastDetectedOcrText = cleaned
                                }
                            }
                        }

                        GoogleLensHelper.redirectPhotoWithGoogleLens(
                            context = context,
                            imageUri = photoUri,
                            onFailure = { errorMsg ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(errorMsg)
                                }
                                Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                            }
                        )
                    } else {
                        waitingForScan = false
                    }
                }

                fun launchCameraForLens() {
                    val currentClip = GoogleLensHelper.getClipboardText(context)
                    lastClipboardText = currentClip
                    lastDetectedOcrText = ""
                    waitingForScan = true
                    waitingForScanTab = currentTab

                    try {
                        val photoUri = GoogleLensHelper.createCaptureImageUri(context)
                        currentLensPhotoUri = photoUri
                        Toast.makeText(context, "Take a photo to scan with Google Lens", Toast.LENGTH_SHORT).show()
                        takeLensPhotoLauncher.launch(photoUri)
                    } catch (_: Exception) {
                        waitingForScan = false
                        GoogleLensHelper.openGoogleLensDirectly(context) { errMsg ->
                            scope.launch { snackbarHostState.showSnackbar(errMsg) }
                            Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                val lensCameraPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    if (isGranted) {
                        launchCameraForLens()
                    } else {
                        val currentClip = GoogleLensHelper.getClipboardText(context)
                        lastClipboardText = currentClip
                        lastDetectedOcrText = ""
                        waitingForScan = true
                        waitingForScanTab = currentTab
                        GoogleLensHelper.openGoogleLensDirectly(context) { errMsg ->
                            waitingForScan = false
                            scope.launch { snackbarHostState.showSnackbar(errMsg) }
                            Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                var clipboardHint by remember { mutableStateOf<String?>(null) }
                fun refreshClipboardHint() {
                    val raw = GoogleLensHelper.getClipboardText(context).trim()
                    clipboardHint = if (raw.length in 2..28 && !raw.contains('\n') && !raw.startsWith("http", ignoreCase = true)) {
                        raw
                    } else null
                }

                val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    refreshClipboardHint()
                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                            refreshClipboardHint()
                            if (waitingForScan) {
                                waitingForScan = false
                                val newClipboard = GoogleLensHelper.getClipboardText(context)
                                if (newClipboard.isNotBlank() && newClipboard != lastClipboardText) {
                                    val cleaned = GoogleLensHelper.cleanLensText(newClipboard)
                                    if (cleaned.isNotBlank()) {
                                        when (waitingForScanTab) {
                                            0 -> executeMeiboSearch(cleaned)
                                            1 -> executeNEMinuteSearch(cleaned)
                                            else -> executeAiResponseSearch(cleaned)
                                        }
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Scanned: $cleaned")
                                        }
                                    }
                                } else if (lastDetectedOcrText.isNotBlank()) {
                                    val cleaned = lastDetectedOcrText
                                    when (waitingForScanTab) {
                                        0 -> executeMeiboSearch(cleaned)
                                        1 -> executeNEMinuteSearch(cleaned)
                                        else -> executeAiResponseSearch(cleaned)
                                    }
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Detected model: $cleaned")
                                    }
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Tap 'Copy text' in Google Lens, then return")
                                    }
                                }
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val audioPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    if (isGranted) {
                        voiceSearchState.startListening(scope)
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar("Microphone permission is required for voice search.")
                        }
                    }
                }

                NeoGrainBackground {
                    if (appLockEnabled && !isAppUnlocked && appLockPin.isNotEmpty()) {
                        AppLockScreen(
                            correctPin = appLockPin,
                            onUnlocked = { isAppUnlocked = true }
                        )
                    } else {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = Color.Transparent,
                            topBar = {
                                Column {
                                    if (showOfflineIndicator && activeTool == null) {
                                        OfflineBanner(visible = !isOnline)
                                    }

                                    if (!showSettings && activeTool == null && currentTab in 0..2) {
                                        OptInTopBar(
                                            currentTab = currentTab,
                                            onToolsClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showToolsMenu = true
                                            },
                                            onTitleClick = {
                                                meiboSearchText = ""
                                                neMinuteSearchText = ""
                                                meiboViewModel.resetState()
                                                neMinuteViewModel.resetState()
                                                aiResponseViewModel.resetState()
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Search reset")
                                                }
                                            },
                                            onScanClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                smartScannerInitialMode = SmartScannerMode.AUTO
                                                showSmartScanner = true
                                            },
                                            onRefreshClick = {
                                                when (currentTab) {
                                                    0 -> {
                                                        val q = meiboSearchText.trim()
                                                        if (q.isNotEmpty()) {
                                                            meiboViewModel.searchWithQuery(q, bypassCache = true)
                                                        } else {
                                                            meiboViewModel.refresh()
                                                        }
                                                    }
                                                    1 -> {
                                                        val q = neMinuteSearchText.trim()
                                                        if (q.isNotEmpty()) {
                                                            neMinuteViewModel.searchWithQuery(q, bypassCache = true)
                                                        } else {
                                                            neMinuteViewModel.refresh()
                                                        }
                                                    }
                                                    else -> {
                                                        val q = meiboSearchText.trim()
                                                        if (q.isNotEmpty()) {
                                                            aiResponseViewModel.searchWithQuery(q, bypassCache = true, preferenceOverride = aiModelPref)
                                                        } else {
                                                            aiResponseViewModel.refresh()
                                                        }
                                                    }
                                                }
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (currentTab == 2) "Refreshing AI compatibility..." else "Refreshing compatibility data..."
                                                    )
                                                }
                                            }
                                        )
                                    }

                                    val showBgUpdateBanner = pendingUpdateRelease == null &&
                                        activeTool == null &&
                                        (isUpdateMinimized ||
                                            bgDownloadState is UpdateDownloadState.Downloading ||
                                            bgInstallState is InstallState.Installing ||
                                            bgInstallState is InstallState.PendingUserConfirmation ||
                                            bgInstallState is InstallState.SignatureConflict ||
                                            bgInstallState is InstallState.Failed ||
                                            bgDownloadState is UpdateDownloadState.Error)
                                    BackgroundUpdateStatusBanner(
                                        visible = showBgUpdateBanner,
                                        release = bgUpdateRelease,
                                        downloadState = bgDownloadState,
                                        installState = bgInstallState,
                                        onExpandClick = {
                                            AppUpdateManager.restoreFromBackground()
                                            bgUpdateRelease?.let { pendingUpdateRelease = it }
                                        },
                                        onCancelClick = {
                                            AppUpdateManager.cancelActiveUpdate(applicationContext)
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Update download cancelled")
                                            }
                                        }
                                    )
                                }
                            },
                            bottomBar = {
                                if (!showSettings && activeTool == null) {
                                    NeoBottomNavigationBar(
                                        currentTab = currentTab,
                                        onTabSelected = { target ->
                                            if (currentTab != target) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                currentTab = target
                                            }
                                        }
                                    )
                                }
                            },
                            snackbarHost = {
                                SnackbarHost(hostState = snackbarHostState) { data ->
                                    NeoSnackbar(message = data.visuals.message)
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (activeTool == null && !showSettings) {
                                            Modifier
                                                .padding(top = innerPadding.calculateTopPadding())
                                                .imePadding()
                                        } else if (activeTool == null) {
                                            Modifier.padding(innerPadding)
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                val currentTool = activeTool
                                if (currentTool != null) {
                                    when (currentTool) {
                                        AppToolId.MODEL_CODE_OCR -> {
                                            ModelCodeScannerScreen(
                                                defaultFlashlight = scannerFlashlight,
                                                hapticFeedbackEnabled = scannerFeedback,
                                                recentScans = recentScans,
                                                onSaveScanRecord = { rec ->
                                                    scope.launch { themePreferences.addScanHistoryRecord(rec) }
                                                },
                                                onLaunchGoogleLens = {
                                                    activeTool = null
                                                    val hasCam = ContextCompat.checkSelfPermission(
                                                        context,
                                                        Manifest.permission.CAMERA
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (hasCam) {
                                                        launchCameraForLens()
                                                    } else {
                                                        lensCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                                    }
                                                },
                                                onSearchModel = { resolvedModel ->
                                                    activeTool = null
                                                    executeSearchForCurrentTab(resolvedModel)
                                                },
                                                showSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                onBackClick = { activeTool = null }
                                            )
                                        }
                                        AppToolId.AI_PHOTO_EXTENDER -> {
                                            AiPhotoExtenderScreen(
                                                showSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                onBackClick = { activeTool = null }
                                            )
                                        }
                                        AppToolId.MAGIC_ERASER -> {
                                            MagicEraserScreen(
                                                showSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                onBackClick = { activeTool = null }
                                            )
                                        }
                                        AppToolId.BLUR_BACKGROUND -> {
                                            BlurBackgroundScreen(
                                                showSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                onBackClick = { activeTool = null }
                                            )
                                        }
                                        AppToolId.IMAGE_UPSCALER -> {
                                            ImageUpscalerScreen(
                                                showSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                onBackClick = { activeTool = null }
                                            )
                                        }
                                    }
                                } else if (showSettings) {
                                    androidx.activity.compose.BackHandler {
                                        showSettings = false
                                        settingsInitialPage = SettingsPage.HOME
                                    }
                                    SettingsScreen(
                                        themePreferences = themePreferences,
                                        showSnackbar = { msg ->
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        },
                                        initialPage = settingsInitialPage,
                                        onUpdateFound = { release ->
                                            pendingUpdateRelease = release
                                        },
                                        onBackClick = {
                                            showSettings = false
                                            settingsInitialPage = SettingsPage.HOME
                                        }
                                    )
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        val currentSearchText = if (currentTab == 1) neMinuteSearchText else meiboSearchText
                                        val crossTabJumps = remember(currentTab, currentSearchText, aiModelPref) {
                                            val q = currentSearchText.trim()
                                            if (q.isEmpty()) {
                                                emptyList()
                                            } else {
                                                buildList {
                                                    if (currentTab != 0) {
                                                        add("Check in Meibo" to {
                                                            currentTab = 0
                                                            executeMeiboSearch(q)
                                                        })
                                                    }
                                                    if (currentTab != 1) {
                                                        add("Check in NE-Minute" to {
                                                            currentTab = 1
                                                            executeNEMinuteSearch(q)
                                                        })
                                                    }
                                                    if (currentTab != 2) {
                                                        add("Check in AI Response" to {
                                                            currentTab = 2
                                                            executeAiResponseSearch(q)
                                                        })
                                                    }
                                                }
                                            }
                                        }
                                        PillSearchBar(
                                            query = currentSearchText,
                                            onQueryChange = { newText ->
                                                meiboSearchText = newText
                                                neMinuteSearchText = newText
                                                didYouMeanSuggestions = emptyList()
                                                debounceJob?.cancel()
                                                autocompleteJob?.cancel()
                                                val trimmed = newText.trim()
                                                if (trimmed.isEmpty()) {
                                                    showAutocompleteDropdown = false
                                                    autocompleteSuggestions = emptyList()
                                                    isLiveAutocompleteLoading = false
                                                    meiboViewModel.updateInputText("")
                                                    neMinuteViewModel.updateInputText("")
                                                    aiResponseViewModel.updateInputText("")
                                                } else {
                                                    aiResponseViewModel.updateInputText(newText)
                                                    debounceJob = scope.launch {
                                                        delay(280)
                                                        meiboViewModel.updateInputText(newText)
                                                        neMinuteViewModel.updateInputText(newText)
                                                    }
                                                    if (trimmed.length >= 2) {
                                                        autocompleteJob = scope.launch {
                                                            delay(250L)
                                                            // 1. Instant 0ms offline Room matches
                                                            val localHits = gsmArenaRepository.searchLocalAutocomplete(trimmed, limit = 8)
                                                            if (localHits.isNotEmpty()) {
                                                                autocompleteSuggestions = localHits
                                                                showAutocompleteDropdown = true
                                                            }
                                                            // 2. Parallel live GSMArena search when online
                                                            if (isOnline) {
                                                                isLiveAutocompleteLoading = true
                                                                val liveHits = gsmArenaRepository.searchLiveAutocomplete(trimmed, limit = 6)
                                                                isLiveAutocompleteLoading = false
                                                                val merged = LinkedHashMap<String, AutocompletePhoneItem>()
                                                                localHits.forEach { merged[it.modelKey] = it }
                                                                liveHits.forEach { live ->
                                                                    if (!merged.containsKey(live.modelKey)) {
                                                                        merged[live.modelKey] = live
                                                                    }
                                                                }
                                                                val combined = merged.values.take(8)
                                                                autocompleteSuggestions = combined
                                                                showAutocompleteDropdown = combined.isNotEmpty()
                                                            } else {
                                                                isLiveAutocompleteLoading = false
                                                                showAutocompleteDropdown = localHits.isNotEmpty()
                                                            }
                                                        }
                                                    } else {
                                                        showAutocompleteDropdown = false
                                                        autocompleteSuggestions = emptyList()
                                                        isLiveAutocompleteLoading = false
                                                    }
                                                }
                                            },
                                            onSearch = {
                                                didYouMeanSuggestions = emptyList()
                                                val q = if (currentTab == 1) neMinuteSearchText else meiboSearchText
                                                executeSearchForCurrentTab(q)
                                            },
                                            placeholderText = if (currentTab == 2) "Ask AI, e.g. Vivo T2 Pro" else "Search model, e.g. V70Elite",
                                            recentSearches = recentSearches,
                                            onRecentSearchClick = { query ->
                                                didYouMeanSuggestions = emptyList()
                                                executeSearchForCurrentTab(query)
                                            },
                                            onDeleteRecentSearch = { query ->
                                                scope.launch(Dispatchers.IO) {
                                                    try {
                                                        database.searchDao().deleteSearchCaseInsensitive(query)
                                                    } catch (_: Exception) {}
                                                }
                                            },
                                            voiceSearchEnabled = voiceSearchEnabled,
                                            isListening = voiceSearchState.isOverlayVisible || voiceSearchState.isListening,
                                            partialVoiceText = "",
                                            onVoiceClick = {
                                                if (voiceSearchState.isOverlayVisible || voiceSearchState.isListening) {
                                                    voiceSearchState.cancelAndClose()
                                                } else {
                                                    val hasPerm = ContextCompat.checkSelfPermission(
                                                        context,
                                                        Manifest.permission.RECORD_AUDIO
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (hasPerm) {
                                                        voiceSearchState.startListening(scope)
                                                    } else {
                                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    }
                                                }
                                            },
                                            didYouMeanSuggestions = didYouMeanSuggestions,
                                            onSuggestionClick = { suggestion ->
                                                didYouMeanSuggestions = emptyList()
                                                executeSearchForCurrentTab(suggestion)
                                            },
                                            onDismissSuggestions = {
                                                didYouMeanSuggestions = emptyList()
                                            },
                                            onScanClick = {
                                                smartScannerInitialMode = SmartScannerMode.AUTO
                                                showSmartScanner = true
                                            },
                                            clipboardHint = clipboardHint,
                                            onPasteClipboardClick = {
                                                clipboardHint?.let { clip ->
                                                    executeSearchForCurrentTab(clip)
                                                    clipboardHint = null
                                                }
                                            },
                                            crossTabJumps = crossTabJumps,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = NeoDimens.ScreenPadding, vertical = 10.dp)
                                        )

                                        AnimatedVisibility(
                                            visible = showAutocompleteDropdown && (autocompleteSuggestions.isNotEmpty() || isLiveAutocompleteLoading),
                                            enter = fadeIn(tween(140)) + expandVertically(tween(160)),
                                            exit = fadeOut(tween(100)) + shrinkVertically(tween(120))
                                        ) {
                                            SearchAutocompleteDropdown(
                                                suggestions = autocompleteSuggestions,
                                                isLiveSearching = isLiveAutocompleteLoading,
                                                onSelect = { selectedItem ->
                                                    didYouMeanSuggestions = emptyList()
                                                    handleAutocompleteSelected(selectedItem)
                                                },
                                                onDismiss = {
                                                    showAutocompleteDropdown = false
                                                    autocompleteJob?.cancel()
                                                    isLiveAutocompleteLoading = false
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = NeoDimens.ScreenPadding)
                                                    .padding(bottom = 8.dp)
                                            )
                                        }

                                        val cycleLayoutMode = remember(appUiConfig.catalogLayoutMode) {
                                            {
                                                val modes = CatalogLayoutMode.entries
                                                val next = modes[(modes.indexOf(appUiConfig.catalogLayoutMode) + 1) % modes.size]
                                                scope.launch {
                                                    themePreferences.setCatalogLayoutMode(next)
                                                    snackbarHostState.showSnackbar("View: ${next.label}")
                                                }
                                                Unit
                                            }
                                        }

                                        val transitionTweenDuration = when {
                                            reduceAnimations -> 1
                                            appUiConfig.motionProfile == MotionProfile.SNAPPY_FAST -> 110
                                            else -> 180
                                        }
                                        AnimatedContent(
                                            targetState = currentTab,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            transitionSpec = {
                                                if (reduceAnimations) {
                                                    fadeIn(tween(1)).togetherWith(fadeOut(tween(1)))
                                                } else if (targetState > initialState) {
                                                    (slideInHorizontally(
                                                        animationSpec = tween(transitionTweenDuration, easing = FastOutSlowInEasing),
                                                        initialOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() }
                                                    ) + fadeIn(tween(transitionTweenDuration, easing = LinearOutSlowInEasing)))
                                                        .togetherWith(
                                                            slideOutHorizontally(
                                                                animationSpec = tween(transitionTweenDuration, easing = FastOutSlowInEasing),
                                                                targetOffsetX = { fullWidth -> (-fullWidth * 0.12f).toInt() }
                                                            ) + fadeOut(tween((transitionTweenDuration - 20).coerceAtLeast(10), easing = FastOutLinearInEasing))
                                                        )
                                                } else {
                                                    (slideInHorizontally(
                                                        animationSpec = tween(transitionTweenDuration, easing = FastOutSlowInEasing),
                                                        initialOffsetX = { fullWidth -> (-fullWidth * 0.12f).toInt() }
                                                    ) + fadeIn(tween(transitionTweenDuration, easing = LinearOutSlowInEasing)))
                                                        .togetherWith(
                                                            slideOutHorizontally(
                                                                animationSpec = tween(transitionTweenDuration, easing = FastOutSlowInEasing),
                                                                targetOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() }
                                                            ) + fadeOut(tween((transitionTweenDuration - 20).coerceAtLeast(10), easing = FastOutLinearInEasing))
                                                        )
                                                }
                                            },
                                            label = "ServerTabTransition"
                                        ) { targetTab ->
                                            when (targetTab) {
                                                0 -> MeiboScreen(
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    },
                                                    onSearchQuery = { query ->
                                                        executeMeiboSearch(query)
                                                    },
                                                    includeDetailsShare = includeDetailsShare,
                                                    shareMethod = shareMethod,
                                                    shareAllSeparator = shareAllSeparator,
                                                    pinnedItems = pinnedItems,
                                                    pinnedIds = pinnedIds,
                                                    onTogglePinProduct = { prod ->
                                                        scope.launch {
                                                            val added = pinnedStorage.togglePinProduct(prod, meiboSearchText)
                                                            snackbarHostState.showSnackbar(if (added) "Pinned glass ✓" else "Removed pin")
                                                        }
                                                    },
                                                    onUnpinItem = { id ->
                                                        scope.launch { pinnedStorage.removePin(id) }
                                                    },
                                                    layoutMode = appUiConfig.catalogLayoutMode,
                                                    onCycleLayoutMode = cycleLayoutMode,
                                                    viewModel = meiboViewModel
                                                )
                                                1 -> NEMinuteScreen(
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    },
                                                    onSearchQuery = { query ->
                                                        executeNEMinuteSearch(query)
                                                    },
                                                    includeDetailsShare = includeDetailsShare,
                                                    shareMethod = shareMethod,
                                                    shareAllSeparator = shareAllSeparator,
                                                    pinnedItems = pinnedItems,
                                                    pinnedIds = pinnedIds,
                                                    onTogglePinItem = { item ->
                                                        scope.launch {
                                                            val added = pinnedStorage.togglePinNEMinute(item, neMinuteSearchText)
                                                            snackbarHostState.showSnackbar(if (added) "Pinned glass ✓" else "Removed pin")
                                                        }
                                                    },
                                                    onUnpinItem = { id ->
                                                        scope.launch { pinnedStorage.removePin(id) }
                                                    },
                                                    layoutMode = appUiConfig.catalogLayoutMode,
                                                    onCycleLayoutMode = cycleLayoutMode,
                                                    viewModel = neMinuteViewModel
                                                )
                                                2 -> AiResponseScreen(
                                                    activeQuery = currentSearchText,
                                                    viewModel = aiResponseViewModel,
                                                    onSearchQuery = { query ->
                                                        executeAiResponseSearch(query)
                                                    },
                                                    onCheckInMeibo = { query ->
                                                        currentTab = 0
                                                        executeMeiboSearch(query)
                                                    },
                                                    onCheckInNEMinute = { query ->
                                                        currentTab = 1
                                                        executeNEMinuteSearch(query)
                                                    },
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showSmartScanner) {
                            SmartScannerScreen(
                                initialMode = smartScannerInitialMode,
                                defaultFlashlight = scannerFlashlight,
                                hapticFeedbackEnabled = scannerFeedback,
                                autoSearchAfterScan = autoSearchAfterScan,
                                saveScanHistory = saveScanHistory,
                                recentScans = recentScans,
                                onSaveScanRecord = { record ->
                                    scope.launch {
                                        themePreferences.addScanHistoryRecord(record)
                                    }
                                },
                                onSearchModel = { resolvedModel ->
                                    showSmartScanner = false
                                    executeSearchForCurrentTab(resolvedModel)
                                },
                                onLaunchGoogleLens = {
                                    showSmartScanner = false
                                    val hasCam = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasCam) {
                                        launchCameraForLens()
                                    } else {
                                        lensCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                showSnackbar = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onDismiss = { showSmartScanner = false }
                            )
                        }

                        if (showManualImeiDialog) {
                            ManualImeiInputDialog(
                                onDismiss = { showManualImeiDialog = false },
                                onSubmitImei = { manualImei ->
                                    handleValidImei(manualImei)
                                }
                            )
                        }

                        if (isImeiLoading) {
                            ImeiLoadingDialog(imei = loadingImeiNumber)
                        }

                        phonecheckResult?.let { result ->
                            ImeiResultPopupSheet(
                                result = result,
                                onSearchModel = { chosenModel ->
                                    phonecheckResult = null
                                    executeSearchForCurrentTab(chosenModel)
                                },
                                onDismiss = {
                                    phonecheckResult = null
                                }
                            )
                        }

                        if (showFirstTimeTipsDialog) {
                            FirstTimeTipsDialog(
                                onDismiss = {
                                    showFirstTimeTipsDialog = false
                                    scope.launch { themePreferences.setHasSeenTips(true) }
                                }
                            )
                        }

                        if (showToolsMenu) {
                            ToolsMenuDialog(
                                onActionSelected = { action ->
                                    showToolsMenu = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (action) {
                                        ToolAction.OpenScanner -> {
                                            smartScannerInitialMode = SmartScannerMode.AUTO
                                            showSmartScanner = true
                                        }
                                        ToolAction.OpenSettings -> {
                                            settingsInitialPage = SettingsPage.HOME
                                            showSettings = true
                                        }
                                        is ToolAction.OpenToolScreen -> {
                                            if (action.toolId == AppToolId.MODEL_CODE_OCR) {
                                                smartScannerInitialMode = SmartScannerMode.MODEL_CODE
                                                showSmartScanner = true
                                            } else {
                                                activeTool = action.toolId
                                            }
                                        }
                                    }
                                },
                                onDismiss = { showToolsMenu = false }
                            )
                        }

                        if (voiceSearchState.isOverlayVisible) {
                            RamblerVoiceOverlay(
                                voiceState = voiceSearchState,
                                onDoneAndSearch = { voiceSearchState.submitCurrentPreview() },
                                onRetry = { voiceSearchState.retryListening(scope) },
                                onCancel = { voiceSearchState.cancelAndClose() }
                            )
                        }

                        pendingUpdateRelease?.let { release ->
                            AppUpdateDialog(
                                release = release,
                                onDismiss = {
                                    dismissedUpdateVersionThisSession = release.versionName
                                    pendingUpdateRelease = null
                                },
                                onMinimizeToBackground = {
                                    pendingUpdateRelease = null
                                },
                                showSnackbar = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onOpenBackupSettings = {
                                    pendingUpdateRelease = null
                                    settingsInitialPage = SettingsPage.BACKUP
                                    showSettings = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean Material 3 Snackbar pill.
 */
@Composable
fun NeoSnackbar(message: String) {
    val colors = NeoTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NeoDimens.ScreenPadding, vertical = 10.dp),
        shape = RoundedCornerShape(14.dp),
        color = colors.selectedChipBg,
        contentColor = colors.selectedChipText,
        shadowElevation = if (colors.isAmoled) 0.dp else 4.dp
    ) {
        Text(
            text = message,
            style = NeoTextStyles.Subtitle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            ),
            color = colors.selectedChipText,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)
        )
    }
}

/**
 * Clean Material 3 Home Header with Tools menu, App Brand + Active Catalog indicator,
 * prominent Smart Scanner pill button, and Refresh action.
 */
@Composable
fun OptInTopBar(
    currentTab: Int,
    onToolsClick: () -> Unit,
    onTitleClick: () -> Unit,
    onScanClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val iconShape = RoundedCornerShape(12.dp)
    val catalogLabel = when (currentTab) {
        0 -> "Meibo Catalog"
        1 -> "NE-Minute Catalog"
        else -> "AI Response"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = NeoDimens.ScreenPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoIconButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = "Open Tools menu",
                    onClick = onToolsClick,
                    size = 42.dp,
                    iconSize = 20.dp,
                    modifier = Modifier.testTag("tools_menu_button")
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onTitleClick
                        )
                        .testTag("top_bar_title"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(iconShape)
                            .background(Color(0xFF161C28))
                            .border(1.dp, colors.border, iconShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "Glass Finder icon",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = "Glass Finder",
                            style = NeoTextStyles.ScreenTitle.copy(
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.sp,
                                lineHeight = 19.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = catalogLabel,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = colors.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Prominent Smart Scanner Pill Button
                Surface(
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onScanClick()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accentContainer,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .height(42.dp)
                        .testTag("top_bar_scan_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "Open Smart Scanner",
                            tint = colors.onAccentContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Scan",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.onAccentContainer,
                            maxLines = 1
                        )
                    }
                }

                NeoIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Refresh search results",
                    onClick = onRefreshClick,
                    size = 42.dp,
                    iconSize = 20.dp,
                    modifier = Modifier.testTag("refresh_action_button")
                )
            }
        }
        NeoDivider()
    }
}

/**
 * Clean 3-tab Material 3 NavigationBar for switching between Meibo, NE-Minute, and AI Response.
 */
@Composable
fun NeoBottomNavigationBar(
    currentTab: Int,
    onTabSelected: (Int) -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card)
            .testTag("bottom_navigation")
    ) {
        NeoDivider()
        NavigationBar(
            containerColor = colors.card,
            contentColor = colors.textPrimary,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets.navigationBars
        ) {
            NavigationBarItem(
                selected = currentTab == 0,
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onTabSelected(0)
                },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = "Meibo Catalog"
                    )
                },
                label = {
                    Text(
                        text = "Meibo",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onAccentContainer,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accentContainer,
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary
                ),
                modifier = Modifier.testTag("tab_meibo")
            )

            NavigationBarItem(
                selected = currentTab == 1,
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onTabSelected(1)
                },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = "NE-Minute Catalog"
                    )
                },
                label = {
                    Text(
                        text = "NE-Minute",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onAccentContainer,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accentContainer,
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary
                ),
                modifier = Modifier.testTag("tab_ne_minute")
            )

            NavigationBarItem(
                selected = currentTab == 2,
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onTabSelected(2)
                },
                icon = {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "AI Response"
                    )
                },
                label = {
                    Text(
                        text = "AI Response",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onAccentContainer,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accentContainer,
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary
                ),
                modifier = Modifier.testTag("tab_ai_response")
            )
        }
    }
}

/**
 * Material 3 App Lock Screen with segmented PIN indicator and clean tactile keypad.
 */
@Composable
fun AppLockScreen(
    correctPin: String,
    onUnlocked: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    LaunchedEffect(enteredPin) {
        if (enteredPin.length == 4) {
            if (enteredPin == correctPin) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onUnlocked()
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                isError = true
                delay(600)
                enteredPin = ""
                isError = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(NeoDimens.ScreenPadding),
        contentAlignment = Alignment.Center
    ) {
        NeoCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            cornerRadius = 20.dp,
            backgroundColor = colors.card,
            contentPadding = PaddingValues(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NeoStickerLabel(
                    text = if (isError) "Wrong PIN" else "Locked",
                    backgroundColor = if (isError) colors.error else colors.accentContainer,
                    textColor = if (isError) Color.White else colors.onAccentContainer,
                    icon = Icons.Default.Lock
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Glass Finder",
                    style = NeoTextStyles.ScreenTitle,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = if (isError) "Incorrect PIN — try again" else "Enter 4-digit PIN to unlock",
                    style = NeoTextStyles.Subtitle,
                    color = if (isError) colors.error else colors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                NeoProgressSegments(
                    totalSegments = 4,
                    filledSegments = enteredPin.length,
                    segmentHeight = 10.dp,
                    spacing = 10.dp,
                    modifier = Modifier.fillMaxWidth(0.65f)
                )

                Spacer(modifier = Modifier.height(24.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(20.dp))

                val keys = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("C", "0", "⌫")
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    keys.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { key ->
                                val isAction = key == "C" || key == "⌫"
                                NeoSecondaryButton(
                                    text = key,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        when (key) {
                                            "C" -> enteredPin = ""
                                            "⌫" -> if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                                            else -> if (enteredPin.length < 4) enteredPin += key
                                        }
                                    },
                                    backgroundColor = if (isAction) colors.secondaryCard else colors.card,
                                    cornerRadius = 14.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp),
                                    contentPadding = PaddingValues(0.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
