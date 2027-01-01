package com.glassfinderpro.aakif

import android.Manifest
import android.app.Activity
import android.content.Intent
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
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val unifiedSearchViewModel: UnifiedSearchViewModel by viewModels()
    private val pendingTapInstallIntent = kotlinx.coroutines.flow.MutableStateFlow<android.content.Intent?>(null)
    @Volatile private var photoToolsVisited: Boolean = false

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (photoToolsVisited && level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching { OfflineModelManager.releaseIdleSessions() }
        }
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            runCatching { AiModeWebViewPool.releaseOnTrimMemory(aggressive = true) }
        } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            runCatching { AiModeWebViewPool.releaseOnTrimMemory(aggressive = false) }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing && !isChangingConfigurations) {
            runCatching { AiModeWebViewPool.destroyAll() }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(AppUpdateManager.EXTRA_OPEN_PENDING_INSTALL, false)) {
            pendingTapInstallIntent.value = intent
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(AppUpdateManager.EXTRA_OPEN_PENDING_INSTALL, false) == true) {
            pendingTapInstallIntent.value = intent
        }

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

            // Offline & App lock preferences
            val showOfflineIndicator by themePreferences.showOfflineIndicator.collectAsState(initial = true)
            val appLockEnabled by themePreferences.appLockEnabled.collectAsState(initial = false)
            val appLockPin by themePreferences.appLockPin.collectAsState(initial = "")
            val voiceSearchEnabled by themePreferences.voiceSearchEnabled.collectAsState(initial = true)

            val recentSearches = emptyList<RecentSearch>()
            val pinnedItems by pinnedStorage.pinnedItems.collectAsStateWithLifecycle(initialValue = emptyList())
            val pinnedIds by pinnedStorage.pinnedIds.collectAsStateWithLifecycle(initialValue = emptySet())
            val unifiedUiState by unifiedSearchViewModel.uiState.collectAsStateWithLifecycle()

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
                val autoBackgroundUpdate by themePreferences.autoBackgroundUpdate.collectAsStateWithLifecycle(initialValue = true)
                val bgUpdateRelease by AppUpdateManager.activeRelease.collectAsStateWithLifecycle()
                val bgDownloadState by AppUpdateManager.downloadState.collectAsStateWithLifecycle()
                val bgInstallState by AppUpdateManager.installState.collectAsStateWithLifecycle()
                val isUpdateMinimized by AppUpdateManager.isMinimizedToBackground.collectAsStateWithLifecycle()
                var showFirstTimeTipsDialog by remember { mutableStateOf(false) }
                var pendingUpdateRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }
                var dismissedUpdateVersionThisSession by remember { mutableStateOf<String?>(null) }
                val activityLifecycleOwner = LocalLifecycleOwner.current

                fun handleDiscoveredRelease(release: AppReleaseInfo) {
                    if (AppUpdateManager.isUpdateWorkActive() || AppUpdateManager.isAwaitingInstallConfirmation()) {
                        return
                    }
                    if (autoBackgroundUpdate) {
                        // Download & verify in background and defer installing until app leaves foreground
                        // so active searches are never closed.
                        AppUpdateManager.startBackgroundDownloadAndInstall(
                            context = applicationContext,
                            release = release,
                            minimized = true,
                            deferInstallUntilBackground = true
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

                // Staged post-frame cleanup only — heavy catalog & APK downloads run via
                // BackgroundSyncWorker when the app goes to background, or via manual Refresh / Check for Updates.
                LaunchedEffect(Unit) {
                    delay(400L)
                    val appCtx = applicationContext
                    val startupExceptionHandler = CoroutineExceptionHandler { _, _ -> }
                    launch(Dispatchers.IO + startupExceptionHandler) {
                        try {
                            AppUpdateManager.cleanupOldApksAsync(appCtx)
                        } catch (_: Throwable) {}
                        try {
                            java.io.File(appCtx.filesDir, "imei_screenshots").deleteRecursively()
                        } catch (_: Throwable) {}
                    }
                }

                // On every ON_RESUME: re-check the current validated network and evict stale keep-alive
                // sockets so returning after minutes in the background never shows a false Offline state.
                DisposableEffect(activityLifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val onlineNow = NetworkMonitor.refreshNow(
                                context = applicationContext,
                                evictStaleConnections = true
                            )
                            unifiedSearchViewModel.onNetworkRestoredOrResumed(onlineNow)
                        }
                    }
                    activityLifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        activityLifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                // When validated connection returns after offline, only finish missing first-launch catalog
                // or active model photo/specs (never trigger large catalog downloads while using the app).
                LaunchedEffect(isOnline) {
                    if (wasOffline && isOnline) {
                        unifiedSearchViewModel.onNetworkRestoredOrResumed(true)
                    }
                    wasOffline = !isOnline
                }

                val snackbarHostState = remember { SnackbarHostState() }
                var showSettings by remember { mutableStateOf(false) }
                var settingsInitialPage by remember { mutableStateOf(SettingsPage.HOME) }
                var activeFeedViewAll by remember { mutableStateOf<HomeFeedViewAll?>(null) }
                var activeSection by remember { mutableStateOf(AppSection.GLASS_FINDER) }
                var visitedSections by remember { mutableStateOf(setOf(AppSection.GLASS_FINDER)) }
                var showPhotoTools by remember { mutableStateOf(false) }
                var sparePartsInitialQuery by remember { mutableStateOf<String?>(null) }
                var sparePartsInitialPart by remember { mutableStateOf(SparePartType.DISPLAY) }
                var sparePartsLookupNonce by remember { mutableIntStateOf(0) }
                var coversInitialQuery by remember { mutableStateOf<String?>(null) }
                var coversInitialPart by remember { mutableStateOf(SparePartType.BACK_COVER) }
                var coversLookupNonce by remember { mutableIntStateOf(0) }
                var activeTool by remember { mutableStateOf<AppToolId?>(null) }
                var activeToolArg by remember { mutableStateOf<String?>(null) }
                var openedToolFromHub by remember { mutableStateOf(false) }
                var searchInputText by remember { mutableStateOf("") }

                val selectSection: (AppSection) -> Unit = { section ->
                    activeSection = section
                    visitedSections = visitedSections + section
                }

                val openPhotoToolsOverlay: () -> Unit = {
                    photoToolsVisited = true
                    showSettings = false
                    settingsInitialPage = SettingsPage.HOME
                    activeFeedViewAll = null
                    showPhotoTools = true
                }

                val openSparePart: (String, SparePartType) -> Unit = { modelName, part ->
                    sparePartsInitialQuery = modelName.trim()
                    sparePartsInitialPart = part
                    sparePartsLookupNonce++
                    activeTool = null
                    activeToolArg = null
                    openedToolFromHub = false
                    selectSection(AppSection.SPARE_PARTS)
                }

                val openCoverLookup: (String, SparePartType) -> Unit = { modelName, part ->
                    coversInitialQuery = modelName.trim()
                    coversInitialPart = if (part.isCover) part else SparePartType.BACK_COVER
                    coversLookupNonce++
                    activeTool = null
                    activeToolArg = null
                    openedToolFromHub = false
                    selectSection(AppSection.COVERS)
                }

                // Launchers for tapping the "Update ready, tap to install" notification directly from foreground Activity
                val notifConfirmInstallLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) {
                    val current = AppUpdateManager.installState.value
                    if (current is InstallState.PendingUserConfirmation) {
                        AppUpdateManager.reconcileAfterConfirmationReturned(
                            context = applicationContext,
                            expectedSessionId = current.sessionId,
                            versionName = current.versionName
                        )
                    }
                }

                val notifLegacyOneTapLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) {
                    val current = AppUpdateManager.installState.value
                    if (current is InstallState.PendingLegacyOneTap) {
                        AppUpdateManager.reconcileLegacyOneTapReturned(
                            context = applicationContext,
                            versionName = current.versionName
                        )
                    }
                }

                val incomingTapInstallIntent by pendingTapInstallIntent.collectAsStateWithLifecycle()
                LaunchedEffect(incomingTapInstallIntent) {
                    val tapIntent = incomingTapInstallIntent ?: return@LaunchedEffect
                    pendingTapInstallIntent.value = null
                    val ver = tapIntent.getStringExtra(AppUpdateManager.EXTRA_INSTALL_VERSION).orEmpty()
                    val apkPath = tapIntent.getStringExtra(AppUpdateManager.EXTRA_INSTALL_APK_PATH).orEmpty()
                    when (val resolution = AppUpdateManager.resolveNotificationTapAction(applicationContext, ver, apkPath)) {
                        is NotificationTapResolution.LaunchConfirmIntent -> {
                            try {
                                val fgIntent = android.content.Intent(resolution.confirmIntent).apply {
                                    flags = flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK.inv()
                                }
                                notifConfirmInstallLauncher.launch(fgIntent)
                            } catch (e: Exception) {
                                AppUpdateManager.reportInstallFailure(
                                    applicationContext,
                                    e.localizedMessage ?: "Unable to open Android installer confirmation."
                                )
                                AppUpdateManager.activeRelease.value?.let { pendingUpdateRelease = it }
                            }
                        }
                        is NotificationTapResolution.LaunchLegacyOneTap -> {
                            val legacyIntent = AppUpdateManager.createLegacyOneTapInstallIntent(
                                applicationContext,
                                resolution.apkFile
                            )
                            if (legacyIntent != null) {
                                try {
                                    notifLegacyOneTapLauncher.launch(legacyIntent)
                                } catch (e: Exception) {
                                    AppUpdateManager.reportInstallFailure(
                                        applicationContext,
                                        e.localizedMessage ?: "Unable to open Android package installer."
                                    )
                                    AppUpdateManager.activeRelease.value?.let { pendingUpdateRelease = it }
                                }
                            } else {
                                AppUpdateManager.activeRelease.value?.let { pendingUpdateRelease = it }
                            }
                        }
                        is NotificationTapResolution.OpenUpdateDialog -> {
                            pendingUpdateRelease = resolution.release
                        }
                        NotificationTapResolution.None -> Unit
                    }
                }

                // Show "Updated to version X" confirmation once after MY_PACKAGE_REPLACED
                LaunchedEffect(Unit) {
                    val updatedVersion = AppUpdateManager.consumeJustUpdatedVersion(applicationContext)
                    if (!updatedVersion.isNullOrBlank()) {
                        snackbarHostState.showSnackbar("Updated to version $updatedVersion")
                    }
                }

                // Clean up legacy seeds & refresh ONLY the currently opened Phone updates tab if stale (off Frame 1)
                LaunchedEffect(Unit) {
                    delay(450L)
                    withContext(Dispatchers.IO) {
                        gsmArenaRepository.purgeLegacyOfflineSeedsOnce()
                        if (NetworkMonitor.isValidatedInternetAvailable(applicationContext)) {
                            unifiedSearchViewModel.refreshActivePhoneUpdatesTabIfStale(force = false)
                        }
                    }
                }

                val latestLaunchesWarning by LatestLaunchesRepository
                    .getInstance(applicationContext)
                    .statusWarning
                    .collectAsStateWithLifecycle()
                LaunchedEffect(latestLaunchesWarning) {
                    val warning = latestLaunchesWarning ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(warning)
                    LatestLaunchesRepository.getInstance(applicationContext).clearStatusWarning()
                }

                val bestDealsWarning by BestDealsRepository
                    .getInstance(applicationContext)
                    .statusWarning
                    .collectAsStateWithLifecycle()
                LaunchedEffect(bestDealsWarning) {
                    val warning = bestDealsWarning ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(warning)
                    BestDealsRepository.getInstance(applicationContext).clearStatusWarning()
                }

                val bestPhonesByPriceWarning by BestPhonesByPriceRepository
                    .getInstance(applicationContext)
                    .statusWarning
                    .collectAsStateWithLifecycle()
                LaunchedEffect(bestPhonesByPriceWarning) {
                    val warning = bestPhonesByPriceWarning ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(warning)
                    BestPhonesByPriceRepository.getInstance(applicationContext).clearStatusWarning()
                }

                val activePhoneUpdatesTab by unifiedSearchViewModel.activePhoneUpdatesTab.collectAsStateWithLifecycle()
                val latestLaunchesSnapshot by unifiedSearchViewModel.latestLaunchesSnapshot.collectAsStateWithLifecycle()
                val isLatestLaunchesRefreshing by unifiedSearchViewModel.isLatestLaunchesRefreshing.collectAsStateWithLifecycle()
                val isLatestLaunchesLoadingMore by unifiedSearchViewModel.isLatestLaunchesLoadingMore.collectAsStateWithLifecycle()
                val bestDealsSnapshot by unifiedSearchViewModel.bestDealsSnapshot.collectAsStateWithLifecycle()
                val isBestDealsRefreshing by unifiedSearchViewModel.isBestDealsRefreshing.collectAsStateWithLifecycle()
                val selectedPriceBracket by unifiedSearchViewModel.selectedPriceBracket.collectAsStateWithLifecycle()
                val priceBracketSnapshots by unifiedSearchViewModel.priceBracketSnapshots.collectAsStateWithLifecycle()
                val loadingPriceBrackets by unifiedSearchViewModel.loadingPriceBrackets.collectAsStateWithLifecycle()
                val activePriceSnapshot = priceBracketSnapshots[selectedPriceBracket]
                    ?: BestPhonesByPriceSnapshot(bracket = selectedPriceBracket)
                val isSelectedPriceBracketLoading = selectedPriceBracket in loadingPriceBrackets

                var selectedDealForDetails by remember { mutableStateOf<BestDealPhone?>(null) }
                var selectedDetailsIsLaunch by remember { mutableStateOf(false) }
                var selectedDetailsLaunchDate by remember { mutableStateOf("") }
                var selectedDetailsLaunchEpochDay by remember { mutableLongStateOf(Long.MIN_VALUE) }
                var activeDealDetails by remember { mutableStateOf<BeebomDealDetails?>(null) }
                var isDealDetailsLoading by remember { mutableStateOf(false) }
                var dealDetailsError by remember { mutableStateOf<String?>(null) }
                var dealDetailsReloadNonce by remember { mutableIntStateOf(0) }
                val context = LocalContext.current

                fun openLaunchDetails(phone: LatestLaunchPhone) {
                    dealDetailsReloadNonce = 0
                    selectedDetailsIsLaunch = true
                    selectedDetailsLaunchDate = phone.launchDateDisplay
                    selectedDetailsLaunchEpochDay = phone.launchDateEpochDay
                    selectedDealForDetails = phone.toDealPhone()
                }

                fun openDealDetails(deal: BestDealPhone) {
                    dealDetailsReloadNonce = 0
                    selectedDetailsIsLaunch = false
                    selectedDetailsLaunchDate = ""
                    selectedDetailsLaunchEpochDay = Long.MIN_VALUE
                    selectedDealForDetails = deal
                }

                // When launches finish refreshing and fill in a previously blank beebomUrl, upgrade the open launch sheet automatically
                LaunchedEffect(latestLaunchesSnapshot.phones, selectedDetailsIsLaunch, selectedDealForDetails?.modelName) {
                    val current = selectedDealForDetails ?: return@LaunchedEffect
                    if (!selectedDetailsIsLaunch || current.beebomDealUrl.isNotBlank()) return@LaunchedEffect
                    val refreshed = latestLaunchesSnapshot.phones.firstOrNull {
                        it.modelName.equals(current.modelName, ignoreCase = true) && it.beebomUrl.isNotBlank()
                    } ?: return@LaunchedEffect
                    selectedDetailsLaunchDate = refreshed.launchDateDisplay
                    selectedDetailsLaunchEpochDay = refreshed.launchDateEpochDay
                    selectedDealForDetails = refreshed.toDealPhone()
                }

                LaunchedEffect(selectedDealForDetails, dealDetailsReloadNonce) {
                    val deal = selectedDealForDetails
                    if (deal == null) {
                        activeDealDetails = null
                        isDealDetailsLoading = false
                        dealDetailsError = null
                        return@LaunchedEffect
                    }
                    if (deal.beebomDealUrl.isBlank()) {
                        activeDealDetails = null
                        isDealDetailsLoading = false
                        dealDetailsError = if (selectedDetailsIsLaunch) {
                            "Refreshing launch specs from Beebom… Tap Retry if this takes a moment."
                        } else {
                            "Unable to load phone details."
                        }
                        if (selectedDetailsIsLaunch) {
                            unifiedSearchViewModel.selectPhoneUpdatesTab(
                                PhoneUpdatesTab.LAUNCHES,
                                forceRefresh = dealDetailsReloadNonce > 0
                            )
                        }
                        return@LaunchedEffect
                    }
                    val cached = unifiedSearchViewModel.getCachedDealDetails(deal)
                    activeDealDetails = cached
                    dealDetailsError = null
                    val forceFetch = dealDetailsReloadNonce > 0
                    val now = System.currentTimeMillis()
                    val isCacheFresh = !forceFetch &&
                        cached != null &&
                        cached.fetchedAtMs > 0L &&
                        (now - cached.fetchedAtMs) < BestDealsRepository.SIX_HOURS_MS
                    if (isCacheFresh) {
                        isDealDetailsLoading = false
                        return@LaunchedEffect
                    }
                    isDealDetailsLoading = true
                    val result = unifiedSearchViewModel.fetchDealDetails(deal, force = forceFetch)
                    if (selectedDealForDetails?.beebomDealUrl != deal.beebomDealUrl) {
                        return@LaunchedEffect
                    }
                    isDealDetailsLoading = false
                    when (result) {
                        is DealDetailsFetchResult.Success -> {
                            activeDealDetails = result.details
                            dealDetailsError = null
                        }
                        is DealDetailsFetchResult.Blocked -> {
                            val label = if (selectedDetailsIsLaunch) "launch details" else "deal details"
                            val msg = "Beebom blocked $label (HTTP ${result.httpStatus})."
                            if (activeDealDetails == null) {
                                dealDetailsError = msg
                            } else {
                                snackbarHostState.showSnackbar("$msg Showing saved specs.")
                            }
                        }
                        is DealDetailsFetchResult.Failed -> {
                            if (activeDealDetails == null) {
                                val fallback = if (selectedDetailsIsLaunch) "Unable to load launch details." else "Unable to load deal details."
                                dealDetailsError = result.reason.ifBlank { fallback }
                            }
                        }
                    }
                }

                fun executeUnifiedSearch(
                    query: String,
                    bypassCache: Boolean = false,
                    fromLatestLaunches: Boolean = false,
                    initialDeviceSpec: DeviceSpecEntity? = null,
                    expectedLaunchYear: Int? = null
                ) {
                    val q = query.trim()
                    selectedDealForDetails = null
                    selectedDetailsIsLaunch = false
                    selectedDetailsLaunchDate = ""
                    selectedDetailsLaunchEpochDay = Long.MIN_VALUE
                    activeFeedViewAll = null
                    unifiedSearchViewModel.dismissAutocomplete()
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    if (q.isEmpty()) return

                    val properName = initialDeviceSpec?.model?.takeIf { it.isNotBlank() }
                        ?: ExactModelMatcher.formatProperDisplayName(q)
                    searchInputText = properName
                    unifiedSearchViewModel.searchAll(
                        query = properName,
                        bypassCache = bypassCache,
                        saveHistory = false,
                        initialDeviceSpec = initialDeviceSpec,
                        fromLatestLaunches = fromLatestLaunches,
                        expectedLaunchYear = expectedLaunchYear
                    )
                }

                fun handleAutocompleteSelected(item: AutocompletePhoneItem) {
                    val q = item.model.trim()
                    if (q.isEmpty()) return
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    searchInputText = q
                    unifiedSearchViewModel.selectAutocompletePhone(
                        item = item,
                        saveHistory = false
                    )
                }

                var didYouMeanSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }

                val voiceSearchState = remember {
                    VoiceSearchState(
                        context = context,
                        onPartialResult = { partial ->
                            if (partial.isNotBlank()) {
                                searchInputText = partial
                                didYouMeanSuggestions = emptyList()
                            }
                        },
                        catalogBiasingProvider = {
                            unifiedSearchViewModel.getVoiceSearchCatalogSnapshot()
                        },
                        onFinalHypotheses = { hypotheses ->
                            val currentCatalog = unifiedSearchViewModel.getVoiceSearchCatalogSnapshot()
                            val dualModels = unifiedSearchViewModel.getVoiceSearchDualNetworkModels()

                            when (
                                val matchResult = VoiceSearchHelper.resolveBestHypothesis(
                                    hypotheses = hypotheses,
                                    catalogModels = currentCatalog,
                                    dualNetworkModels = dualModels
                                )
                            ) {
                                is VoiceMatchResult.ExactMatch -> {
                                    didYouMeanSuggestions = emptyList()
                                    executeUnifiedSearch(matchResult.matchedModel)
                                }
                                is VoiceMatchResult.MultipleMatches -> {
                                    searchInputText = matchResult.cleanedQuery
                                    didYouMeanSuggestions = matchResult.choices
                                    unifiedSearchViewModel.dismissAutocomplete()
                                }
                                is VoiceMatchResult.NoMatch -> {
                                    searchInputText = matchResult.cleanedQuery
                                    didYouMeanSuggestions = emptyList()
                                    if (matchResult.cleanedQuery.isNotBlank()) {
                                        unifiedSearchViewModel.onQueryTyped(matchResult.cleanedQuery, isOnline)
                                    }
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
                                val isOverlayOpen = showSettings ||
                                    showPhotoTools ||
                                    activeTool != null ||
                                    activeFeedViewAll != null ||
                                    selectedDealForDetails != null
                                val showOfflineBanner = showOfflineIndicator &&
                                    activeTool == null &&
                                    !showPhotoTools &&
                                    !isOnline
                                val showAppModeHeader = !isOverlayOpen

                                Column {
                                    if (showOfflineIndicator && activeTool == null && !showPhotoTools) {
                                        OfflineBanner(visible = !isOnline)
                                    }

                                    AppModeHeader(
                                        activeSection = activeSection,
                                        visible = showAppModeHeader,
                                        applyStatusBarPadding = !showOfflineBanner,
                                        onSelectSection = selectSection,
                                        onTitleClick = {
                                            selectedDealForDetails = null
                                            activeFeedViewAll = null
                                            if (activeSection != AppSection.GLASS_FINDER) {
                                                selectSection(AppSection.GLASS_FINDER)
                                            } else {
                                                searchInputText = ""
                                                didYouMeanSuggestions = emptyList()
                                                unifiedSearchViewModel.resetAll()
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Search reset")
                                                }
                                            }
                                        },
                                        onOpenSettings = {
                                            settingsInitialPage = SettingsPage.HOME
                                            showSettings = true
                                        },
                                        onOpenPhotoTools = openPhotoToolsOverlay
                                    )

                                    val showBgUpdateBanner = pendingUpdateRelease == null &&
                                        activeTool == null &&
                                        (isUpdateMinimized ||
                                            bgDownloadState is UpdateDownloadState.Downloading ||
                                            bgInstallState is InstallState.Verifying ||
                                            bgInstallState is InstallState.ReadyForBackgroundInstall ||
                                            bgInstallState is InstallState.Installing ||
                                            bgInstallState is InstallState.PendingUserConfirmation ||
                                            bgInstallState is InstallState.PendingLegacyOneTap ||
                                            bgInstallState is InstallState.Cancelled ||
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
                            snackbarHost = {
                                SnackbarHost(hostState = snackbarHostState) { data ->
                                    NeoSnackbar(
                                        message = data.visuals.message,
                                        onDismiss = { data.dismiss() }
                                    )
                                }
                            }
                        ) { innerPadding ->
                            val bannerConsumesStatusBar = showOfflineIndicator &&
                                activeTool == null &&
                                !showPhotoTools &&
                                !isOnline
                            CompositionLocalProvider(
                                LocalStatusBarConsumedByBanner provides bannerConsumesStatusBar
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (activeTool == null && !showSettings && !showPhotoTools && activeFeedViewAll == null && selectedDealForDetails == null) {
                                                if (activeSection == AppSection.GLASS_FINDER) {
                                                    Modifier
                                                        .padding(top = innerPadding.calculateTopPadding())
                                                        .imePadding()
                                                } else {
                                                    Modifier.padding(top = innerPadding.calculateTopPadding())
                                                }
                                            } else if (activeTool == null && !showSettings && !showPhotoTools && (selectedDealForDetails != null || activeFeedViewAll != null)) {
                                                Modifier.padding(top = innerPadding.calculateTopPadding())
                                            } else if (activeTool == null && !showPhotoTools) {
                                                Modifier.padding(innerPadding)
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                // Single permanent hidden root host for pooled AI Mode WebViews
                                // (outside AnimatedContent so tab switching never re-parents an attached child).
                                AiModeWebViewHost()
                                val currentTool = activeTool
                                if (currentTool != null) {
                                    val closeToolOrReturnToHub: () -> Unit = {
                                        if (openedToolFromHub && currentTool != AppToolId.PHOTO_STUDIO_HUB) {
                                            activeTool = null
                                            activeToolArg = null
                                            openedToolFromHub = false
                                            openPhotoToolsOverlay()
                                        } else {
                                            activeTool = null
                                            activeToolArg = null
                                            openedToolFromHub = false
                                        }
                                    }
                                    AnimatedContent(
                                        targetState = currentTool,
                                        transitionSpec = {
                                            if (reduceAnimations) {
                                                EnterTransition.None togetherWith ExitTransition.None
                                            } else {
                                                (fadeIn(tween(180)) + slideInHorizontally(tween(180)) { it / 18 }) togetherWith
                                                    fadeOut(tween(130))
                                            }
                                        },
                                        label = "photo_studio_tool_transition"
                                    ) { tool ->
                                        when (tool) {
                                            AppToolId.PHOTO_STUDIO_HUB -> {
                                                UnifiedPhotoEditorScreen(
                                                    onBack = {
                                                        activeTool = null
                                                        activeToolArg = null
                                                        openedToolFromHub = false
                                                    },
                                                    onOpenPassportStudio = { modeArg ->
                                                        openedToolFromHub = true
                                                        activeToolArg = modeArg
                                                        activeTool = AppToolId.PASSPORT_PHOTO_STUDIO
                                                    },
                                                    onOpenLegacyPhotoTool = { toolKey ->
                                                        openedToolFromHub = true
                                                        when (toolKey) {
                                                            "eraser" -> {
                                                                activeToolArg = null
                                                                activeTool = AppToolId.MAGIC_ERASER
                                                            }
                                                            "blur" -> {
                                                                activeToolArg = null
                                                                activeTool = AppToolId.BLUR_BACKGROUND
                                                            }
                                                            "upscale" -> {
                                                                activeToolArg = null
                                                                activeTool = AppToolId.IMAGE_UPSCALER
                                                            }
                                                            "extender" -> {
                                                                activeToolArg = null
                                                                activeTool = AppToolId.AI_PHOTO_EXTENDER
                                                            }
                                                            else -> {
                                                                activeToolArg = PassportStudioLaunchMode.PASSPORT.id
                                                                activeTool = AppToolId.PASSPORT_PHOTO_STUDIO
                                                            }
                                                        }
                                                    },
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    }
                                                )
                                            }
                                            AppToolId.DISPLAY_COMBO -> {
                                                DisplayComboScreen(
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    },
                                                    onBackClick = closeToolOrReturnToHub,
                                                    glassRecentSearches = emptyList(),
                                                    pinnedGlassItems = emptyList()
                                                )
                                            }
                                            AppToolId.PASSPORT_PHOTO_STUDIO -> {
                                                PassportPhotoStudioScreen(
                                                    initialMode = PassportStudioLaunchMode.fromArg(activeToolArg),
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    },
                                                    onBackClick = closeToolOrReturnToHub
                                                )
                                            }
                                            AppToolId.AI_PHOTO_EXTENDER -> {
                                                AiPhotoExtenderScreen(
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    },
                                                    onBackClick = closeToolOrReturnToHub
                                                )
                                            }
                                            AppToolId.MAGIC_ERASER -> {
                                                MagicEraserScreen(
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    },
                                                    onBackClick = closeToolOrReturnToHub
                                                )
                                            }
                                            AppToolId.BLUR_BACKGROUND -> {
                                                val isColorChanger = activeToolArg.equals("color", ignoreCase = true)
                                                BlurBackgroundScreen(
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    },
                                                    onBackClick = closeToolOrReturnToHub,
                                                    initialBackgroundMode = if (isColorChanger) {
                                                        BlurBackgroundMode.COLOUR
                                                    } else {
                                                        BlurBackgroundMode.BLUR_PHOTO
                                                    },
                                                    initialFocusBackgroundTab = isColorChanger
                                                )
                                            }
                                            AppToolId.IMAGE_UPSCALER -> {
                                                ImageUpscalerScreen(
                                                    showSnackbar = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    },
                                                    onBackClick = closeToolOrReturnToHub
                                                )
                                            }
                                        }
                                    }
                                } else if (showPhotoTools) {
                                    androidx.activity.compose.BackHandler {
                                        showPhotoTools = false
                                    }
                                    UnifiedPhotoEditorScreen(
                                        onBack = { showPhotoTools = false },
                                        onOpenPassportStudio = { modeArg ->
                                            openedToolFromHub = true
                                            activeToolArg = modeArg
                                            activeTool = AppToolId.PASSPORT_PHOTO_STUDIO
                                        },
                                        onOpenLegacyPhotoTool = { toolKey ->
                                            openedToolFromHub = true
                                            when (toolKey) {
                                                "eraser" -> {
                                                    activeToolArg = null
                                                    activeTool = AppToolId.MAGIC_ERASER
                                                }
                                                "blur" -> {
                                                    activeToolArg = null
                                                    activeTool = AppToolId.BLUR_BACKGROUND
                                                }
                                                "upscale" -> {
                                                    activeToolArg = null
                                                    activeTool = AppToolId.IMAGE_UPSCALER
                                                }
                                                "extender" -> {
                                                    activeToolArg = null
                                                    activeTool = AppToolId.AI_PHOTO_EXTENDER
                                                }
                                                else -> {
                                                    activeToolArg = PassportStudioLaunchMode.PASSPORT.id
                                                    activeTool = AppToolId.PASSPORT_PHOTO_STUDIO
                                                }
                                            }
                                        },
                                        showSnackbar = { msg ->
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )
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
                                        lastSearchedModel = searchInputText.trim(),
                                        onUpdateFound = { release ->
                                            pendingUpdateRelease = release
                                        },
                                        onOpenPhotoTools = openPhotoToolsOverlay,
                                        onBackClick = {
                                            showSettings = false
                                            settingsInitialPage = SettingsPage.HOME
                                        }
                                    )
                                } else if (!unifiedUiState.showResultsLayout && selectedDealForDetails != null) {
                                    val deal = selectedDealForDetails!!
                                    val isLaunchView = selectedDetailsIsLaunch
                                    val launchDateLabel = selectedDetailsLaunchDate
                                    val launchYear = remember(launchDateLabel, selectedDetailsLaunchEpochDay) {
                                        Regex("""\b(201\d|202\d)\b""").find(launchDateLabel)
                                            ?.groupValues?.getOrNull(1)?.toIntOrNull()
                                    }
                                    val detailsFallbackTimestamp = when {
                                        isLaunchView -> latestLaunchesSnapshot.fetchedAtMs
                                        deal.discountPercent > 0 -> bestDealsSnapshot.fetchedAtMs
                                        else -> activePriceSnapshot.fetchedAtMs
                                    }
                                    DealDetailsScreen(
                                        deal = deal,
                                        dealsFetchedAtMs = detailsFallbackTimestamp,
                                        details = activeDealDetails,
                                        isLoading = isDealDetailsLoading,
                                        errorMessage = dealDetailsError,
                                        isLaunchDetail = isLaunchView,
                                        launchDateLabel = launchDateLabel,
                                        onRetryClick = { dealDetailsReloadNonce++ },
                                        onBuyClick = { target ->
                                            val outcome = StoreAppOpener.openStoreBuyTarget(context, target)
                                            if (!outcome.opened) {
                                                scope.launch { snackbarHostState.showSnackbar("Could not open store or browser") }
                                            }
                                        },
                                        onFindTemperedGlassClick = { modelName ->
                                            val seededPhoto = (activeDealDetails?.imageUrl?.ifBlank { deal.imageUrl } ?: deal.imageUrl)
                                                .trim()
                                                .takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                                                .orEmpty()
                                            val parsedName = ExactModelMatcher.formatProperDisplayName(modelName)
                                            val displayRows = activeDealDetails?.sections
                                                ?.firstOrNull { it.category == DealSpecCategory.DISPLAY }
                                                ?.rows
                                                .orEmpty()
                                            val sizeRowText = displayRows.firstOrNull {
                                                it.label.contains("size", ignoreCase = true)
                                            }?.value.orEmpty()
                                            val parsedInches = Regex("""(\d\.\d{1,2})\s*(?:inch|inches|")""", RegexOption.IGNORE_CASE)
                                                .find(sizeRowText)
                                                ?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                                            val resolutionText = displayRows.firstOrNull {
                                                it.label.contains("resolution", ignoreCase = true)
                                            }?.value
                                            val refreshText = displayRows.firstOrNull {
                                                it.label.contains("refresh", ignoreCase = true)
                                            }?.value
                                            val panelTypeText = displayRows.firstOrNull {
                                                it.label.equals("type", ignoreCase = true) || it.label.contains("display type", ignoreCase = true)
                                            }?.value
                                            val launchSpec = if (isLaunchView) {
                                                DeviceSpecEntity(
                                                    modelKey = SmartQueryEngine.normalizeModelKeyForMatch(parsedName),
                                                    model = parsedName,
                                                    brand = GsmArenaRepository.extractBrandFromModel(parsedName),
                                                    displayInches = parsedInches,
                                                    displayPanel = panelTypeText,
                                                    resolution = resolutionText,
                                                    refreshRate = refreshText,
                                                    imageUrl = seededPhoto,
                                                    launchDate = launchDateLabel.takeIf { it.isNotBlank() },
                                                    verifiedInches = parsedInches.takeIf { it > 4.0 }?.toFloat()
                                                )
                                            } else {
                                                null
                                            }
                                            selectedDealForDetails = null
                                            selectedDetailsIsLaunch = false
                                            selectedDetailsLaunchDate = ""
                                            selectedDetailsLaunchEpochDay = Long.MIN_VALUE
                                            activeFeedViewAll = null
                                            executeUnifiedSearch(
                                                query = parsedName,
                                                fromLatestLaunches = isLaunchView,
                                                initialDeviceSpec = launchSpec,
                                                expectedLaunchYear = if (isLaunchView) launchYear else null
                                            )
                                        },
                                        onFindSparePartsClick = { modelName ->
                                            selectedDealForDetails = null
                                            selectedDetailsIsLaunch = false
                                            selectedDetailsLaunchDate = ""
                                            selectedDetailsLaunchEpochDay = Long.MIN_VALUE
                                            activeFeedViewAll = null
                                            openSparePart(modelName, SparePartType.DISPLAY)
                                        },
                                        onFindCoverClick = { modelName ->
                                            selectedDealForDetails = null
                                            selectedDetailsIsLaunch = false
                                            selectedDetailsLaunchDate = ""
                                            selectedDetailsLaunchEpochDay = Long.MIN_VALUE
                                            activeFeedViewAll = null
                                            openCoverLookup(modelName, SparePartType.BACK_COVER)
                                        },
                                        onShareDealClick = { shareText ->
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                            }
                                            runCatching {
                                                context.startActivity(Intent.createChooser(sendIntent, "Share ${deal.modelName}"))
                                            }.onFailure {
                                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                                    as? android.content.ClipboardManager
                                                cm?.setPrimaryClip(
                                                    android.content.ClipData.newPlainText(deal.modelName, shareText)
                                                )
                                                val copiedLabel = if (isLaunchView) "Copied phone details to clipboard" else "Copied deal details to clipboard"
                                                scope.launch { snackbarHostState.showSnackbar(copiedLabel) }
                                            }
                                        },
                                        onBackClick = {
                                            selectedDealForDetails = null
                                            selectedDetailsIsLaunch = false
                                            selectedDetailsLaunchDate = ""
                                            selectedDetailsLaunchEpochDay = Long.MIN_VALUE
                                            dealDetailsReloadNonce = 0
                                        }
                                    )
                                } else if (!unifiedUiState.showResultsLayout && activeFeedViewAll == HomeFeedViewAll.LATEST_LAUNCHES) {
                                    LatestLaunchesViewAllScreen(
                                        launches = latestLaunchesSnapshot.phones,
                                        hasMore = latestLaunchesSnapshot.hasMorePages,
                                        isLoadingMore = isLatestLaunchesLoadingMore,
                                        onLoadMoreClick = {
                                            unifiedSearchViewModel.loadMoreLatestLaunches()
                                        },
                                        onPhoneClick = { modelName ->
                                            val matched = latestLaunchesSnapshot.phones.firstOrNull {
                                                it.modelName.equals(modelName, ignoreCase = true)
                                            }
                                            if (matched != null) {
                                                openLaunchDetails(matched)
                                            } else {
                                                executeUnifiedSearch(modelName, fromLatestLaunches = true)
                                            }
                                        },
                                        onLaunchPhoneClick = { phone ->
                                            openLaunchDetails(phone)
                                        },
                                        onBackClick = { activeFeedViewAll = null }
                                    )
                                } else if (!unifiedUiState.showResultsLayout && activeFeedViewAll == HomeFeedViewAll.BEST_DEALS) {
                                    BestDealsViewAllScreen(
                                        deals = bestDealsSnapshot.deals,
                                        fetchedAtMs = bestDealsSnapshot.fetchedAtMs,
                                        onDealClick = { deal ->
                                            openDealDetails(deal)
                                        },
                                        onBackClick = { activeFeedViewAll = null }
                                    )
                                } else if (!unifiedUiState.showResultsLayout && activeFeedViewAll == HomeFeedViewAll.BEST_PHONES_BY_PRICE) {
                                    BestPhonesByPriceViewAllScreen(
                                        bracket = selectedPriceBracket,
                                        phones = activePriceSnapshot.phones,
                                        fetchedAtMs = activePriceSnapshot.fetchedAtMs,
                                        onPhoneClick = { phone ->
                                            openDealDetails(phone.toDealPhone())
                                        },
                                        onBackClick = { activeFeedViewAll = null }
                                    )
                                } else if (activeSection != AppSection.GLASS_FINDER) {
                                    androidx.activity.compose.BackHandler {
                                        selectSection(AppSection.GLASS_FINDER)
                                    }
                                    AnimatedContent(
                                        targetState = activeSection,
                                        transitionSpec = {
                                            if (reduceAnimations) {
                                                EnterTransition.None togetherWith ExitTransition.None
                                            } else {
                                                (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 28 }) togetherWith
                                                    fadeOut(tween(150))
                                            }
                                        },
                                        label = "shell_secondary_section_transition"
                                    ) { section ->
                                        when (section) {
                                            AppSection.SPARE_PARTS -> {
                                                if (AppSection.SPARE_PARTS in visitedSections) {
                                                    DisplayComboScreen(
                                                        showSnackbar = { msg ->
                                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                                        },
                                                        onBackClick = { selectSection(AppSection.GLASS_FINDER) },
                                                        embeddedInShell = true,
                                                        initialQuery = sparePartsInitialQuery,
                                                        initialPart = sparePartsInitialPart,
                                                        initialLookupNonce = sparePartsLookupNonce,
                                                        glassRecentSearches = emptyList(),
                                                        pinnedGlassItems = emptyList(),
                                                        onFindTemperedGlass = { modelName ->
                                                            selectSection(AppSection.GLASS_FINDER)
                                                            executeUnifiedSearch(modelName)
                                                        },
                                                        onFindSpareParts = { modelName, part ->
                                                            openSparePart(modelName, part)
                                                        },
                                                        onFindCover = { modelName, part ->
                                                            openCoverLookup(modelName, part)
                                                        }
                                                    )
                                                }
                                            }
                                            AppSection.COVERS -> {
                                                if (AppSection.COVERS in visitedSections) {
                                                    CoversScreen(
                                                        showSnackbar = { msg ->
                                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                                        },
                                                        onBackClick = { selectSection(AppSection.GLASS_FINDER) },
                                                        embeddedInShell = true,
                                                        initialQuery = coversInitialQuery,
                                                        initialPart = coversInitialPart,
                                                        initialLookupNonce = coversLookupNonce,
                                                        glassRecentSearches = emptyList(),
                                                        pinnedGlassItems = emptyList(),
                                                        onFindTemperedGlass = { modelName ->
                                                            selectSection(AppSection.GLASS_FINDER)
                                                            executeUnifiedSearch(modelName)
                                                        },
                                                        onFindSpareParts = { modelName, part ->
                                                            openSparePart(modelName, part)
                                                        },
                                                        onFindCover = { modelName, part ->
                                                            openCoverLookup(modelName, part)
                                                        }
                                                    )
                                                }
                                            }
                                            AppSection.GLASS_FINDER -> Unit
                                        }
                                    }
                                } else if (!unifiedUiState.showResultsLayout) {
                                    HomeLookupSearchScreen(
                                        query = searchInputText,
                                        onQueryChange = { newText ->
                                            searchInputText = newText
                                            didYouMeanSuggestions = emptyList()
                                            unifiedSearchViewModel.onQueryTyped(newText, isOnline)
                                        },
                                        onSearch = {
                                            didYouMeanSuggestions = emptyList()
                                            executeUnifiedSearch(searchInputText)
                                        },
                                        voiceSearchEnabled = voiceSearchEnabled,
                                        isListening = voiceSearchState.isOverlayVisible || voiceSearchState.isListening,
                                        partialVoiceText = voiceSearchState.partialText,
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
                                        onScanClick = null,
                                        showAutocompleteDropdown = unifiedUiState.showAutocompleteDropdown &&
                                            !voiceSearchState.isListening &&
                                            !voiceSearchState.isOverlayVisible,
                                        autocompleteSuggestions = unifiedUiState.autocompleteSuggestions,
                                        isLiveAutocompleteLoading = unifiedUiState.isLiveAutocompleteLoading,
                                        onAutocompleteSelect = { selectedItem ->
                                            didYouMeanSuggestions = emptyList()
                                            handleAutocompleteSelected(selectedItem)
                                        },
                                        onAutocompleteSearchDirect = { directQuery ->
                                            didYouMeanSuggestions = emptyList()
                                            executeUnifiedSearch(directQuery)
                                        },
                                        onDismissAutocomplete = {
                                            unifiedSearchViewModel.dismissAutocomplete()
                                        },
                                        didYouMeanSuggestions = didYouMeanSuggestions,
                                        onDidYouMeanClick = { suggestion ->
                                            didYouMeanSuggestions = emptyList()
                                            executeUnifiedSearch(suggestion)
                                        },
                                        onDismissDidYouMean = {
                                            didYouMeanSuggestions = emptyList()
                                        },
                                        onPasteClipboardClick = {
                                            val rawClip = GoogleLensHelper.getClipboardText(context).trim()
                                            val cleaned = GoogleLensHelper.cleanLensText(rawClip)
                                            if (cleaned.isNotBlank()) {
                                                executeUnifiedSearch(cleaned)
                                            } else {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Clipboard is empty")
                                                }
                                            }
                                        },
                                        showPhoneUpdatesSection = true,
                                        selectedPhoneUpdatesTab = activePhoneUpdatesTab,
                                        onSelectPhoneUpdatesTab = { tab ->
                                            unifiedSearchViewModel.selectPhoneUpdatesTab(tab)
                                        },
                                        latestLaunches = latestLaunchesSnapshot.phones,
                                        isLatestLaunchesLoading = isLatestLaunchesRefreshing,
                                        onLatestLaunchClick = { modelName ->
                                            val matched = latestLaunchesSnapshot.phones.firstOrNull {
                                                it.modelName.equals(modelName, ignoreCase = true)
                                            }
                                            if (matched != null) {
                                                openLaunchDetails(matched)
                                            } else {
                                                executeUnifiedSearch(modelName, fromLatestLaunches = true)
                                            }
                                        },
                                        onLatestLaunchPhoneClick = { phone ->
                                            openLaunchDetails(phone)
                                        },
                                        onRetryLatestLaunches = {
                                            unifiedSearchViewModel.selectPhoneUpdatesTab(
                                                PhoneUpdatesTab.LAUNCHES,
                                                forceRefresh = true
                                            )
                                        },
                                        onViewAllLatestLaunches = {
                                            activeFeedViewAll = HomeFeedViewAll.LATEST_LAUNCHES
                                        },
                                        bestDeals = bestDealsSnapshot.deals,
                                        bestDealsFetchedAtMs = bestDealsSnapshot.fetchedAtMs,
                                        isBestDealsLoading = isBestDealsRefreshing,
                                        onBestDealClick = { deal ->
                                            openDealDetails(deal)
                                        },
                                        onRetryBestDeals = {
                                            unifiedSearchViewModel.selectPhoneUpdatesTab(
                                                PhoneUpdatesTab.DEALS,
                                                forceRefresh = true
                                            )
                                        },
                                        onViewAllBestDeals = {
                                            activeFeedViewAll = HomeFeedViewAll.BEST_DEALS
                                        },
                                        selectedPriceBracket = selectedPriceBracket,
                                        bestPhonesByPrice = activePriceSnapshot.phones,
                                        bestPhonesByPriceFetchedAtMs = activePriceSnapshot.fetchedAtMs,
                                        isBestPhonesByPriceLoading = isSelectedPriceBracketLoading,
                                        onSelectPriceBracket = { bracket ->
                                            unifiedSearchViewModel.selectPriceBracket(bracket)
                                        },
                                        onBestPricePhoneClick = { phone ->
                                            openDealDetails(phone.toDealPhone())
                                        },
                                        onRetryBestPhonesByPrice = {
                                            unifiedSearchViewModel.refreshSelectedPriceBracketIfStale(force = true)
                                        },
                                        onViewAllBestPhonesByPrice = {
                                            activeFeedViewAll = HomeFeedViewAll.BEST_PHONES_BY_PRICE
                                        },
                                        onViewAllPhoneUpdates = { tab ->
                                            activeFeedViewAll = tab.toViewAllTarget()
                                        },
                                        recentSearches = recentSearches,
                                        onRecentSearchClick = { query ->
                                            didYouMeanSuggestions = emptyList()
                                            executeUnifiedSearch(query)
                                        },
                                        onDeleteRecentSearch = { query ->
                                            unifiedSearchViewModel.deleteRecentSearch(query)
                                        },
                                        onClearAllRecentSearches = {
                                            unifiedSearchViewModel.clearAllRecentSearches()
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    androidx.activity.compose.BackHandler {
                                        searchInputText = ""
                                        didYouMeanSuggestions = emptyList()
                                        unifiedSearchViewModel.resetAll()
                                    }
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        PillSearchBar(
                                            query = searchInputText,
                                            onQueryChange = { newText ->
                                                searchInputText = newText
                                                didYouMeanSuggestions = emptyList()
                                                unifiedSearchViewModel.onQueryTyped(newText, isOnline)
                                            },
                                            onSearch = {
                                                didYouMeanSuggestions = emptyList()
                                                executeUnifiedSearch(searchInputText)
                                            },
                                            placeholderText = "Search a phone model, e.g. Samsung A54",
                                            recentSearches = emptyList(),
                                            onRecentSearchClick = { query ->
                                                didYouMeanSuggestions = emptyList()
                                                executeUnifiedSearch(query)
                                            },
                                            onDeleteRecentSearch = { query ->
                                                unifiedSearchViewModel.deleteRecentSearch(query)
                                            },
                                            voiceSearchEnabled = voiceSearchEnabled,
                                            isListening = voiceSearchState.isOverlayVisible || voiceSearchState.isListening,
                                            partialVoiceText = voiceSearchState.partialText,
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
                                                executeUnifiedSearch(suggestion)
                                            },
                                            onDismissSuggestions = {
                                                didYouMeanSuggestions = emptyList()
                                            },
                                            onScanClick = null,
                                            clipboardHint = null,
                                            onPasteClipboardClick = {
                                                val rawClip = GoogleLensHelper.getClipboardText(context).trim()
                                                val cleaned = GoogleLensHelper.cleanLensText(rawClip)
                                                if (cleaned.isNotBlank()) {
                                                    executeUnifiedSearch(cleaned)
                                                } else {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("Clipboard is empty")
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = NeoDimens.ScreenPadding, vertical = 10.dp)
                                        )

                                        AnimatedVisibility(
                                            visible = unifiedUiState.showAutocompleteDropdown &&
                                                searchInputText.trim().length >= 2 &&
                                                !voiceSearchState.isListening &&
                                                !voiceSearchState.isOverlayVisible,
                                            enter = fadeIn(tween(140)) + expandVertically(tween(160)),
                                            exit = fadeOut(tween(100)) + shrinkVertically(tween(120))
                                        ) {
                                            SearchAutocompleteDropdown(
                                                query = searchInputText,
                                                suggestions = unifiedUiState.autocompleteSuggestions,
                                                isLiveSearching = unifiedUiState.isLiveAutocompleteLoading,
                                                onSelect = { selectedItem ->
                                                    didYouMeanSuggestions = emptyList()
                                                    handleAutocompleteSelected(selectedItem)
                                                },
                                                onSearchDirect = { directQuery ->
                                                    didYouMeanSuggestions = emptyList()
                                                    executeUnifiedSearch(directQuery)
                                                },
                                                onDismiss = {
                                                    unifiedSearchViewModel.dismissAutocomplete()
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = NeoDimens.ScreenPadding)
                                                    .padding(bottom = 8.dp)
                                            )
                                        }

                                        val cycleLayoutMode = remember(appUiConfig.catalogLayoutMode) {
                                            {
                                                val next = if (appUiConfig.catalogLayoutMode == CatalogLayoutMode.COMPACT) {
                                                    CatalogLayoutMode.LIST
                                                } else {
                                                    CatalogLayoutMode.COMPACT
                                                }
                                                scope.launch {
                                                    themePreferences.setCatalogLayoutMode(next)
                                                    snackbarHostState.showSnackbar("View: ${next.label}")
                                                }
                                                Unit
                                            }
                                        }

                                        UnifiedSearchScreen(
                                            uiState = unifiedUiState,
                                            recentSearches = recentSearches,
                                            latestLaunches = latestLaunchesSnapshot.phones,
                                            onDeleteRecentSearch = { query ->
                                                unifiedSearchViewModel.deleteRecentSearch(query)
                                            },
                                            onClearAllRecentSearches = {
                                                unifiedSearchViewModel.clearAllRecentSearches()
                                            },
                                            onSearchQuery = { query ->
                                                executeUnifiedSearch(query)
                                            },
                                            onLatestLaunchClick = { modelName ->
                                                val matched = latestLaunchesSnapshot.phones.firstOrNull {
                                                    it.modelName.equals(modelName, ignoreCase = true)
                                                }
                                                if (matched != null) {
                                                    openLaunchDetails(matched)
                                                } else {
                                                    executeUnifiedSearch(modelName, fromLatestLaunches = true)
                                                }
                                            },
                                            onRefreshAll = {
                                                val q = searchInputText.trim()
                                                if (q.isNotEmpty()) {
                                                    executeUnifiedSearch(q, bypassCache = true)
                                                } else {
                                                    unifiedSearchViewModel.refreshAll()
                                                }
                                            },
                                            onRetryAi = { unifiedSearchViewModel.retryAi() },
                                            onRetryMeibo = { unifiedSearchViewModel.retryMeibo() },
                                            onRetryNEMinute = { unifiedSearchViewModel.retryNEMinute() },
                                            onSelectCatalogTab = { tab ->
                                                unifiedSearchViewModel.selectCatalogTab(tab)
                                            },
                                            onSelectMeiboCategory = { categoryId ->
                                                unifiedSearchViewModel.selectMeiboCategory(categoryId)
                                            },
                                            includeDetailsShare = includeDetailsShare,
                                            shareMethod = shareMethod,
                                            shareAllSeparator = shareAllSeparator,
                                            pinnedItems = pinnedItems,
                                            pinnedIds = pinnedIds,
                                            onTogglePinProduct = { prod ->
                                                scope.launch {
                                                    val added = pinnedStorage.togglePinProduct(prod, searchInputText)
                                                    snackbarHostState.showSnackbar(if (added) "Pinned glass ✓" else "Removed pin")
                                                }
                                            },
                                            onTogglePinNEMinute = { item ->
                                                scope.launch {
                                                    val added = pinnedStorage.togglePinNEMinute(item, searchInputText)
                                                    snackbarHostState.showSnackbar(if (added) "Pinned glass ✓" else "Removed pin")
                                                }
                                            },
                                            onUnpinItem = { id ->
                                                scope.launch { pinnedStorage.removePin(id) }
                                            },
                                            layoutMode = appUiConfig.catalogLayoutMode,
                                            onCycleLayoutMode = cycleLayoutMode,
                                            showSnackbar = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            onCheckDisplayCombo = { modelName ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                openSparePart(modelName, SparePartType.DISPLAY)
                                            },
                                            onFindSpareParts = { modelName ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                openSparePart(modelName, SparePartType.DISPLAY)
                                            },
                                            onFindCover = { modelName ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                openCoverLookup(modelName, SparePartType.BACK_COVER)
                                            },
                                            onStartGlassAiFallback = {
                                                unifiedSearchViewModel.startGlassAiFallback(forceRefresh = true)
                                            },
                                            onStopGlassAiFallback = {
                                                unifiedSearchViewModel.stopGlassAiFallback()
                                            },
                                            onOpenGlassCaptcha = {
                                                unifiedSearchViewModel.openGlassCaptchaSheet()
                                            },
                                            onDismissGlassCaptcha = {
                                                unifiedSearchViewModel.dismissGlassCaptchaSheet()
                                            },
                                            onContinueGlassCaptcha = {
                                                unifiedSearchViewModel.continueAfterGlassCaptcha()
                                            },
                                            onSkipGlassCaptcha = {
                                                unifiedSearchViewModel.skipGlassCaptchaAndFinish()
                                            }
                                        )
                                    }
                                }
                            }
                            }
                        }

                        if (showFirstTimeTipsDialog) {
                            FirstTimeTipsDialog(
                                onDismiss = {
                                    showFirstTimeTipsDialog = false
                                    scope.launch { themePreferences.setHasSeenTips(true) }
                                }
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
fun NeoSnackbar(
    message: String,
    onDismiss: (() -> Unit)? = null
) {
    var visible by remember(message) { mutableStateOf(true) }
    LaunchedEffect(message) {
        visible = true
        kotlinx.coroutines.delay(1800L)
        visible = false
        kotlinx.coroutines.delay(220L)
        onDismiss?.invoke()
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "floating_toast_alpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 14f,
        animationSpec = tween(durationMillis = 200),
        label = "floating_toast_offset"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .graphicsLayer {
                    this.alpha = alpha
                    translationY = offsetY
                },
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0F1626).copy(alpha = 0.96f),
            contentColor = Color(0xFFF1F5FB),
            border = BorderStroke(1.dp, Color(0xFF222E48)),
            shadowElevation = 10.dp
        ) {
            Text(
                text = message,
                style = NeoTextStyles.Body.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp
                ),
                color = Color(0xFFF1F5FB),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

/**
 * Compact Home Header: Logo, "Glass Finder" title, then Scan and menu buttons.
 */
@Composable
fun OptInTopBar(
    applyStatusBarPadding: Boolean = true,
    onToolsClick: () -> Unit,
    onTitleClick: () -> Unit,
    onScanClick: () -> Unit,
    onRefreshClick: () -> Unit = {}
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val iconShape = RoundedCornerShape(10.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .testTag("opt_in_top_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
                .padding(horizontal = NeoDimens.ScreenPadding, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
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
                        .size(34.dp)
                        .clip(iconShape)
                        .background(Color(0xFF2563EB))
                        .border(1.dp, colors.border, iconShape)
                        .testTag("top_bar_logo"),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.app_logo),
                        contentDescription = "Glass Finder icon",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = "Glass Finder",
                    style = NeoTextStyles.ScreenTitle.copy(
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp,
                        lineHeight = 20.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onScanClick()
                    },
                    shape = RoundedCornerShape(11.dp),
                    color = colors.accentContainer,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .height(40.dp)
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
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "Scan",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.onAccentContainer,
                            maxLines = 1
                        )
                    }
                }

                NeoIconButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = "Open menu",
                    onClick = onToolsClick,
                    size = 40.dp,
                    iconSize = 20.dp,
                    cornerRadius = 11.dp,
                    modifier = Modifier.testTag("tools_menu_button")
                )
            }
        }
        NeoDivider()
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
