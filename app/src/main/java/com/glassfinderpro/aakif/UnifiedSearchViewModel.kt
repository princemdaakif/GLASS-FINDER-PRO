package com.glassfinderpro.aakif

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

private const val UNIFIED_VM_TAG = "UnifiedSearchViewModel"

enum class CatalogApiTab(val label: String) {
    MEIBO("Meibo"),
    NE_MINUTE("NE-Minute")
}

@Immutable
data class UnifiedSearchUiState(
    val activeQuery: String = "",
    val hasSearched: Boolean = false,
    val isLatestLaunchSearch: Boolean = false,
    // Top Basic Device Spec Overview
    val activeDeviceSpec: DeviceSpecEntity? = null,
    val isSpecDetailsLoading: Boolean = false,
    // Direct GSMArena Top Model Card (loaded in background AFTER match list appears)
    val gsmArenaCardState: GsmArenaModelCardState = GsmArenaModelCardState(),
    // Live GSMArena Autocomplete (up to 25 dynamic Phone & Tablet items)
    val autocompleteSuggestions: List<AutocompletePhoneItem> = emptyList(),
    val autocompleteDeviceFilter: DeviceTypeFilter = DeviceTypeFilter.ALL,
    val isLiveAutocompleteLoading: Boolean = false,
    val showAutocompleteDropdown: Boolean = false,
    // Merged Glass Groups (identical model lists merged into one card; searched model excluded)
    val mergedGlassGroups: List<MergedGlassGroup> = emptyList(),
    // Top Section: Compatible Models Response (Meibo + NE-Minute Only)
    val aiState: AiResponseUiState = AiResponseUiState.Idle,
    val aiModelPreference: AiModelPreference = AiModelPreference.AUTO,
    // Bottom Section: Instant 0ms 2-Tab Catalog Switcher (Meibo | NE-Minute)
    val selectedCatalogTab: CatalogApiTab = CatalogApiTab.MEIBO,
    // Tab 1: Meibo Catalog API
    val meiboCategories: List<CategoryItem> = emptyList(),
    val selectedMeiboCategoryId: String = "",
    val meiboProducts: List<ProductItem> = emptyList(),
    val meiboResolution: SearchResolutionInfo? = null,
    val isMeiboLoading: Boolean = false,
    val meiboError: String? = null,
    // Tab 2: NE-Minute Catalog API
    val neMinuteItems: List<NEMinuteItem> = emptyList(),
    val neMinuteResolution: SearchResolutionInfo? = null,
    val isNEMinuteLoading: Boolean = false,
    val neMinuteError: String? = null,
    // Automatic 6-prompt Google AI Mode fallback when local catalogs have no shared models
    val glassFallback: GlassAiFallbackState = GlassAiFallbackState()
) {
    val isAnyLoading: Boolean
        get() = aiState is AiResponseUiState.Loading ||
            isMeiboLoading ||
            isNEMinuteLoading

    val showResultsLayout: Boolean
        get() = hasSearched

    val selectedDeviceSpec: DeviceSpec?
        get() {
            val base = activeDeviceSpec?.toBasicDeviceSpec()
            val cardSpecs = gsmArenaCardState.specs ?: return base
            val cardPhoto = gsmArenaCardState.photoUri?.takeIf { it.isNotBlank() }
            if (base == null) {
                return DeviceSpec(
                    model = cardSpecs.modelName,
                    brand = cardSpecs.brand,
                    deviceType = cardSpecs.deviceType,
                    imageUrl = cardPhoto,
                    gsmArenaUrl = cardSpecs.deviceUrl,
                    resolution = cardSpecs.resolution,
                    processor = cardSpecs.chipset,
                    ramStorage = cardSpecs.memory,
                    batteryCharging = cardSpecs.battery,
                    launchDate = cardSpecs.launchDate
                )
            }
            return base.copy(
                imageUrl = base.imageUrl ?: cardPhoto,
                resolution = base.resolution ?: cardSpecs.resolution,
                processor = base.processor ?: cardSpecs.chipset,
                ramStorage = base.ramStorage ?: cardSpecs.memory,
                batteryCharging = base.batteryCharging ?: cardSpecs.battery,
                launchDate = base.launchDate ?: cardSpecs.launchDate
            )
        }
}

/**
 * Unified ViewModel orchestrating:
 * 1. Permanent local storage + pre-normalized search index (`CatalogIndexRepository`)
 *    for both Meibo and NE-Minute catalogs, refreshed in parallel in the background.
 * 2. Pure catalog compatibility matching (Meibo + NE-Minute merged & deduplicated, zero AI/guessing).
 * 3. Background GSMArena model card (photo & specs) launched strictly AFTER match results appear.
 */
class UnifiedSearchViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val catalogIndexRepository by lazy { CatalogIndexRepository.getInstance(appContext) }
    private val aiRepository by lazy { AiResponseRepository(appContext) }
    private val meiboRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }
    private val gsmArenaRepository by lazy { GsmArenaRepository.getInstance(appContext) }
    private val gsmArenaModelCardRepository by lazy { GsmArenaModelCardRepository.getInstance(appContext) }
    private val latestLaunchesRepository by lazy { LatestLaunchesRepository.getInstance(appContext) }
    private val bestDealsRepository by lazy { BestDealsRepository.getInstance(appContext) }
    private val bestPhonesByPriceRepository by lazy { BestPhonesByPriceRepository.getInstance(appContext) }
    private val dealDetailsRepository by lazy { DealDetailsRepository.getInstance(appContext) }
    private val searchDao by lazy { AppDatabase.getDatabase(appContext).searchDao() }

    /** Saved newest phones launched in India (loaded instantaneously from device storage). */
    val latestLaunchesSnapshot: StateFlow<LatestLaunchesSnapshot>
        get() = latestLaunchesRepository.snapshot

    val isLatestLaunchesRefreshing: StateFlow<Boolean>
        get() = latestLaunchesRepository.isRefreshing

    val isLatestLaunchesLoadingMore: StateFlow<Boolean>
        get() = latestLaunchesRepository.isLoadingMore

    fun loadMoreLatestLaunches() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            latestLaunchesRepository.loadMore()
        }
    }

    fun getCachedDealDetails(deal: BestDealPhone): BeebomDealDetails? {
        return dealDetailsRepository.getCachedDetails(deal.beebomDealUrl)
    }

    suspend fun fetchDealDetails(
        deal: BestDealPhone,
        force: Boolean = false
    ): DealDetailsFetchResult {
        return dealDetailsRepository.getOrFetchDetails(deal = deal, force = force)
    }

    /** Saved best mobile deals sorted by discount % (loaded instantaneously from device storage). */
    val bestDealsSnapshot: StateFlow<BestDealsSnapshot>
        get() = bestDealsRepository.snapshot

    val isBestDealsRefreshing: StateFlow<Boolean>
        get() = bestDealsRepository.isRefreshing

    private val _activePhoneUpdatesTab = MutableStateFlow(PhoneUpdatesTab.LAUNCHES)
    val activePhoneUpdatesTab: StateFlow<PhoneUpdatesTab> = _activePhoneUpdatesTab.asStateFlow()

    /** Lazy per-chip Best Phones by Price state (default 15K, 12-hour per-bracket cache). */
    val selectedPriceBracket: StateFlow<PriceBracketOption>
        get() = bestPhonesByPriceRepository.selectedBracket

    val priceBracketSnapshots: StateFlow<Map<PriceBracketOption, BestPhonesByPriceSnapshot>>
        get() = bestPhonesByPriceRepository.snapshots

    val loadingPriceBrackets: StateFlow<Set<PriceBracketOption>>
        get() = bestPhonesByPriceRepository.loadingBrackets

    fun selectPhoneUpdatesTab(tab: PhoneUpdatesTab, forceRefresh: Boolean = false) {
        _activePhoneUpdatesTab.value = tab
        loadPhoneUpdatesTabIfStale(tab = tab, force = forceRefresh)
    }

    fun refreshActivePhoneUpdatesTabIfStale(force: Boolean = false) {
        loadPhoneUpdatesTabIfStale(tab = _activePhoneUpdatesTab.value, force = force)
    }

    private fun loadPhoneUpdatesTabIfStale(tab: PhoneUpdatesTab, force: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            when (tab) {
                PhoneUpdatesTab.LAUNCHES -> {
                    latestLaunchesRepository.refreshIfStale(
                        force = force,
                        maxAgeMs = LatestLaunchesRepository.SIX_HOURS_MS
                    )
                }
                PhoneUpdatesTab.DEALS -> {
                    bestDealsRepository.refreshIfStale(
                        force = force,
                        maxAgeMs = BestDealsRepository.SIX_HOURS_MS
                    )
                }
                PhoneUpdatesTab.BY_PRICE -> {
                    bestPhonesByPriceRepository.loadBracketIfStale(
                        bracket = bestPhonesByPriceRepository.selectedBracket.value,
                        force = force,
                        maxAgeMs = BestPhonesByPriceRepository.TWELVE_HOURS_MS
                    )
                }
            }
        }
    }

    fun selectPriceBracket(bracket: PriceBracketOption, forceRefresh: Boolean = false) {
        bestPhonesByPriceRepository.selectBracket(bracket)
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            bestPhonesByPriceRepository.loadBracketIfStale(
                bracket = bracket,
                force = forceRefresh,
                maxAgeMs = BestPhonesByPriceRepository.TWELVE_HOURS_MS
            )
        }
    }

    fun refreshSelectedPriceBracketIfStale(force: Boolean = false) {
        val currentBracket = bestPhonesByPriceRepository.selectedBracket.value
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            bestPhonesByPriceRepository.loadBracketIfStale(
                bracket = currentBracket,
                force = force,
                maxAgeMs = BestPhonesByPriceRepository.TWELVE_HOURS_MS
            )
        }
    }

    /** Combined in-memory model catalog for Voice Search hypothesis resolution. */
    val indexedModels = CopyOnWriteArraySet<String>()

    /** Search history saving is disabled across all sections. */
    val recentSearches: StateFlow<List<RecentSearch>> =
        MutableStateFlow<List<RecentSearch>>(emptyList()).asStateFlow()

    private val _uiState = MutableStateFlow(UnifiedSearchUiState())
    val uiState: StateFlow<UnifiedSearchUiState> = _uiState.asStateFlow()

    private val safeHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            Log.e(UNIFIED_VM_TAG, "Unhandled coroutine error", throwable)
        }
    }

    private var searchMasterJob: Job? = null
    private var meiboJob: Job? = null
    private var neMinuteJob: Job? = null
    private var autocompleteJob: Job? = null
    private var catalogRefreshJob: Job? = null
    private var gsmArenaCardJob: Job? = null
    private var deviceSpecJob: Job? = null
    private var photoTimeoutJob: Job? = null
    private var glassFallbackJob: Job? = null

    @Volatile
    private var photoTimedOutForQuery: String? = null

    @Volatile
    private var activeRequireExplicitNetworkMatch: Boolean = false

    @Volatile
    private var activeExpectedLaunchYear: Int? = null

    internal var photoLoadingTimeoutMs: Long = 10_000L

    init {
        CatalogCorrections.init(appContext)
        initializeCatalogIndexAndBackgroundSync()
    }

    private fun initializeCatalogIndexAndBackgroundSync() {
        // Observe Meibo categories from the local index repository
        viewModelScope.launch(safeHandler) {
            catalogIndexRepository.meiboCategories.collectLatest { cats ->
                if (cats.isNotEmpty()) {
                    _uiState.update { it.copy(meiboCategories = cats) }
                }
            }
        }

        // Whenever the local normalized catalog index loads or finishes a parallel background refresh,
        // update voice-search labels and refresh active query results seamlessly without touching GSMArena card.
        viewModelScope.launch(Dispatchers.Default + safeHandler) {
            catalogIndexRepository.indexVersion.collectLatest { version ->
                if (version <= 0L) return@collectLatest
                val index = catalogIndexRepository.getCurrentIndex()
                indexedModels.clear()
                if (index.allCleanLabels.isNotEmpty()) {
                    indexedModels.addAll(index.allCleanLabels)
                }

                val current = _uiState.value
                val q = current.activeQuery.trim()
                if (current.hasSearched && q.isNotEmpty()) {
                    val outcome = index.search(
                        rawQuery = q,
                        meiboCategoryId = "",
                        requireExplicitNetworkMatch = activeRequireExplicitNetworkMatch
                    )
                    val mergedGroups = GlassGroupMerger.mergeGroups(
                        query = q,
                        meiboProducts = outcome.meiboProducts,
                        neMinuteItems = outcome.neMinuteItems,
                        dualNetworkModels = index.dualNetworkModels
                    )
                    val compatResponse = aiRepository.buildResponseFromOutcome(
                        rawInput = q,
                        outcome = outcome,
                        existingHeroSpec = current.activeDeviceSpec
                    )
                    val hasRealSharedModels = mergedGroups.any { it.models.isNotEmpty() }
                    if (hasRealSharedModels && current.glassFallback.isRunning) {
                        stopGlassAiFallbackInternal(clearState = true)
                    }
                    _uiState.update { latest ->
                        if (!latest.activeQuery.equals(q, ignoreCase = true)) return@update latest
                        latest.copy(
                            mergedGlassGroups = mergedGroups,
                            aiState = AiResponseUiState.Success(compatResponse),
                            meiboProducts = outcome.meiboProducts,
                            meiboResolution = SearchResolutionInfo(q, q, null),
                            isMeiboLoading = false,
                            meiboError = null,
                            neMinuteItems = outcome.neMinuteItems,
                            neMinuteResolution = SearchResolutionInfo(q, q, null),
                            isNEMinuteLoading = false,
                            neMinuteError = null,
                            glassFallback = if (hasRealSharedModels) GlassAiFallbackState() else latest.glassFallback
                        )
                    }
                    val fb = _uiState.value.glassFallback
                    if (!hasRealSharedModels &&
                        !index.isEmpty &&
                        !fb.isRunning &&
                        !fb.hasCompleted &&
                        !fb.isPausedBlocked &&
                        !fb.fromSessionCache &&
                        !fb.statusText.startsWith("Stopped")
                    ) {
                        startGlassAiFallback(query = q)
                    }
                }
            }
        }

        // Load permanent Room catalogs first (< 50ms); download ONLY on first launch when Room is empty.
        // Ongoing catalog updates run in BackgroundSyncWorker when the app goes to the background,
        // or when the user explicitly taps manual Refresh.
        catalogRefreshJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            NetworkHelper.initDiskCache(appContext)
            try {
                gsmArenaRepository.purgeLegacyOfflineSeedsOnce()
            } catch (_: Throwable) {
            }
            catalogIndexRepository.downloadInitialCatalogsIfEmpty()
        }
    }

    /**
     * Called on every ON_RESUME or when validated internet returns.
     * Never starts heavy catalog or app-update downloads while the user is actively using the app;
     * ONLY completes a missing first-launch catalog download (if Room is still empty) and retries
     * photo/specs for the currently displayed model if they failed while offline.
     */
    fun onNetworkRestoredOrResumed(isOnline: Boolean) {
        if (!isOnline) return
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            if (catalogIndexRepository.getCurrentIndex().isEmpty) {
                catalogIndexRepository.downloadInitialCatalogsIfEmpty()
            }
            // Only refresh the currently opened Phone updates tab; unopened tabs wait until opened.
            refreshActivePhoneUpdatesTabIfStale(force = false)
        }
        val state = _uiState.value
        val activeQ = state.activeQuery.trim()
        if (state.hasSearched && activeQ.isNotEmpty()) {
            val card = state.gsmArenaCardState
            val missingPhotoAndSpecs = card.photoUri.isNullOrBlank() &&
                card.specs == null &&
                state.activeDeviceSpec == null &&
                !card.isLoading
            if (missingPhotoAndSpecs) {
                val resolvedBrandHint = inferResolvedBrandHint(
                    activeQ,
                    CatalogSearchOutcome(
                        query = activeQ,
                        matchedModels = emptyList(),
                        meiboProducts = state.meiboProducts,
                        neMinuteItems = state.neMinuteItems,
                        fromMeiboCount = state.meiboProducts.size,
                        fromNeMinuteCount = state.neMinuteItems.size,
                        latencyMs = 1L,
                        hasCatalogData = !catalogIndexRepository.getCurrentIndex().isEmpty
                    )
                )
                launchDeviceSpecLookup(
                    query = activeQ,
                    preferredDetailUrl = null,
                    bypassCache = false,
                    resolvedBrandHint = resolvedBrandHint
                )
                launchGsmArenaCardLookup(
                    activeQuery = activeQ,
                    fetchQuery = if (resolvedBrandHint != null && GsmArenaRepository.extractBrandFromModel(activeQ).isBlank()) {
                        "$resolvedBrandHint $activeQ"
                    } else {
                        activeQ
                    }
                )
            }
        }
    }

    fun setAiModelPreference(preference: AiModelPreference) {
        if (_uiState.value.aiModelPreference != preference) {
            _uiState.update { it.copy(aiModelPreference = preference) }
        }
    }

    fun setAutocompleteDeviceFilter(filter: DeviceTypeFilter) {
        if (_uiState.value.autocompleteDeviceFilter != filter) {
            _uiState.update { it.copy(autocompleteDeviceFilter = filter) }
        }
    }

    fun selectCatalogTab(tab: CatalogApiTab) {
        if (_uiState.value.selectedCatalogTab != tab) {
            _uiState.update { it.copy(selectedCatalogTab = tab) }
        }
    }

    fun deleteRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            searchDao.deleteSearchCaseInsensitive(clean)
        }
    }

    fun clearAllRecentSearches() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            searchDao.clearAll()
        }
    }

    private fun saveSearchHistoryAsync(@Suppress("UNUSED_PARAMETER") cleanModelName: String) {
        // History saving is disabled across all sections.
    }

    fun getVoiceSearchCatalogSnapshot(): Set<String> {
        val index = catalogIndexRepository.getCurrentIndex()
        val state = _uiState.value
        val out = LinkedHashSet<String>(index.allCleanLabels.size + indexedModels.size + 32)
        out.addAll(index.allCleanLabels)
        out.addAll(indexedModels)
        BlockedGlassTypeFilter.filterAllowedMeiboProducts(state.meiboProducts)
            .forEach { out.addAll(it.mobiles) }
        BlockedGlassTypeFilter.filterAllowedNeMinuteItems(state.neMinuteItems)
            .forEach { item ->
                out.addAll(item.compatibleDevices)
                item.deviceGroups.forEach { g -> out.addAll(g.devices) }
            }
        return out
    }

    fun getVoiceSearchDualNetworkModels(): Set<String> {
        return catalogIndexRepository.getCurrentIndex().dualNetworkModels
    }

    /**
     * Simple, strict typed-text model autocomplete backed by local catalog labels,
     * Room cache, and live GSMArena lookup. Only models matching the typed text are shown.
     */
    fun onQueryTyped(text: String, isOnline: Boolean) {
        autocompleteJob?.cancel()
        val trimmed = text.trim()

        if (trimmed.isEmpty()) {
            resetAll()
            return
        }

        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    showAutocompleteDropdown = false,
                    autocompleteSuggestions = emptyList(),
                    isLiveAutocompleteLoading = false
                )
            }
            return
        }

        autocompleteJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            delay(65L)
            val expandedLookup = ExactModelMatcher.expandQueryForAutocomplete(trimmed)
            val cachedPrimary = gsmArenaRepository.searchCachedAutocomplete(
                query = expandedLookup,
                limit = 15,
                filter = DeviceTypeFilter.ALL
            ).filter { GlassGroupMerger.matchesTypedQuery(it.model, it.brand, trimmed) }
            val cachedHits = if (!expandedLookup.equals(trimmed, ignoreCase = true) && cachedPrimary.size < 15) {
                val rawCached = gsmArenaRepository.searchCachedAutocomplete(
                    query = trimmed,
                    limit = 15,
                    filter = DeviceTypeFilter.ALL
                ).filter { GlassGroupMerger.matchesTypedQuery(it.model, it.brand, trimmed) }
                (cachedPrimary + rawCached).distinctBy { it.modelKey }
            } else {
                cachedPrimary
            }

            val localCatalogHits = buildLocalCatalogSuggestions(trimmed, limit = 15)
            val immediateMerged = mergeAndFilterSuggestions(
                primary = cachedHits,
                secondary = localCatalogHits,
                typedQuery = trimmed,
                rankQuery = expandedLookup,
                limit = 15
            )

            _uiState.update { state ->
                state.copy(
                    autocompleteSuggestions = immediateMerged,
                    isLiveAutocompleteLoading = isOnline,
                    showAutocompleteDropdown = immediateMerged.isNotEmpty() || isOnline
                )
            }

            if (!isOnline) {
                _uiState.update {
                    it.copy(
                        autocompleteSuggestions = immediateMerged,
                        isLiveAutocompleteLoading = false,
                        showAutocompleteDropdown = immediateMerged.isNotEmpty()
                    )
                }
                return@launch
            }

            delay(85L)

            val liveHits = try {
                val primaryLive = gsmArenaRepository.searchLiveAutocomplete(expandedLookup, limit = 25)
                    .filter { GlassGroupMerger.matchesTypedQuery(it.model, it.brand, trimmed) }
                if (primaryLive.isNotEmpty() || expandedLookup.equals(trimmed, ignoreCase = true)) {
                    primaryLive
                } else {
                    gsmArenaRepository.searchLiveAutocomplete(trimmed, limit = 25)
                        .filter { GlassGroupMerger.matchesTypedQuery(it.model, it.brand, trimmed) }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }

            val finalList = mergeAndFilterSuggestions(
                primary = immediateMerged,
                secondary = liveHits,
                typedQuery = trimmed,
                rankQuery = expandedLookup,
                limit = 15
            )
            _uiState.update {
                it.copy(
                    autocompleteSuggestions = finalList,
                    isLiveAutocompleteLoading = false,
                    showAutocompleteDropdown = finalList.isNotEmpty() || trimmed.length >= 2
                )
            }
        }
    }

    private fun buildLocalCatalogSuggestions(typedQuery: String, limit: Int): List<AutocompletePhoneItem> {
        val out = LinkedHashMap<String, AutocompletePhoneItem>(limit * 2)

        // Include newly launched phones first so updated models (e.g. Nothing Phone (4c)) always appear
        // even before Meibo/NE-Minute catalogs or GSMArena autocomplete catch up.
        val latestPhones = latestLaunchesRepository.snapshot.value.phones
        for (phone in latestPhones) {
            val cleanName = ExactModelMatcher.formatProperDisplayName(phone.modelName).trim()
            if (cleanName.isEmpty()) continue
            val brand = GsmArenaRepository.extractBrandFromModel(cleanName)
            if (!GlassGroupMerger.matchesTypedQuery(cleanName, brand, typedQuery)) continue
            val key = SmartQueryEngine.normalizeModelKeyForMatch(cleanName).ifBlank {
                ExactModelMatcher.toCompactSearchKey(cleanName)
            }
            if (key.isEmpty()) continue
            val trustedPhoto = phone.imageUrl.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }.orEmpty()
            out.putIfAbsent(
                key,
                AutocompletePhoneItem(
                    modelKey = key,
                    model = cleanName,
                    brand = brand,
                    imageUrl = trustedPhoto,
                    isCached = true
                )
            )
        }

        // Scan ALL clean catalog labels (no early unsorted break) so rankAutocompleteItems picks the best hits.
        val labels = catalogIndexRepository.getCurrentIndex().allCleanLabels
        for (label in labels) {
            val brand = GsmArenaRepository.extractBrandFromModel(label)
            if (!GlassGroupMerger.matchesTypedQuery(label, brand, typedQuery)) continue
            val key = SmartQueryEngine.normalizeModelKeyForMatch(label).ifBlank {
                ExactModelMatcher.toCompactSearchKey(label)
            }
            if (key.isEmpty() || out.containsKey(key)) continue
            out[key] = AutocompletePhoneItem(
                modelKey = key,
                model = label,
                brand = brand,
                imageUrl = "",
                isCached = true
            )
        }
        return out.values.toList()
    }

    private fun mergeAndFilterSuggestions(
        primary: List<AutocompletePhoneItem>,
        secondary: List<AutocompletePhoneItem>,
        typedQuery: String,
        rankQuery: String = typedQuery,
        limit: Int
    ): List<AutocompletePhoneItem> {
        val merged = LinkedHashMap<String, AutocompletePhoneItem>(primary.size + secondary.size)
        for (item in primary) {
            if (!GlassGroupMerger.matchesTypedQuery(item.model, item.brand, typedQuery)) continue
            val key = item.modelKey.ifBlank { SmartQueryEngine.normalizeModelKeyForMatch(item.model) }
            merged.putIfAbsent(key, item)
        }
        for (item in secondary) {
            if (!GlassGroupMerger.matchesTypedQuery(item.model, item.brand, typedQuery)) continue
            val key = item.modelKey.ifBlank { SmartQueryEngine.normalizeModelKeyForMatch(item.model) }
            val existing = merged[key]
            if (existing == null) {
                merged[key] = item
            } else {
                merged[key] = existing.copy(
                    imageUrl = existing.imageUrl.ifBlank { item.imageUrl },
                    gsmArenaUrl = existing.gsmArenaUrl.ifBlank { item.gsmArenaUrl },
                    displayInches = if (existing.displayInches > 4.0) existing.displayInches else item.displayInches,
                    specSnippet = existing.specSnippet.ifBlank { item.specSnippet }
                )
            }
        }
        return gsmArenaRepository.rankAutocompleteItems(
            items = merged.values.toList(),
            rawQuery = rankQuery,
            limit = limit
        ).filter { GlassGroupMerger.matchesTypedQuery(it.model, it.brand, typedQuery) }
    }

    fun dismissAutocomplete() {
        autocompleteJob?.cancel()
        _uiState.update {
            it.copy(
                showAutocompleteDropdown = false,
                isLiveAutocompleteLoading = false
            )
        }
    }

    fun selectAutocompletePhone(
        item: AutocompletePhoneItem,
        saveHistory: Boolean = true,
        preferenceOverride: AiModelPreference? = null
    ) {
        val model = item.model.trim()
        if (model.isEmpty()) return

        val resolvedItemImage = listOf(item.imageUrl, item.cachedSpec?.imageUrl.orEmpty())
            .firstOrNull { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
            .orEmpty()

        val immediateSpec = item.cachedSpec?.let { cached ->
            val sanitizedCached = if (GsmArenaRepository.isTrustedDeviceImageUrl(cached.imageUrl)) {
                cached
            } else {
                cached.copy(imageUrl = resolvedItemImage)
            }
            if (sanitizedCached.imageUrl.isBlank() && resolvedItemImage.isNotBlank()) {
                sanitizedCached.copy(imageUrl = resolvedItemImage)
            } else {
                sanitizedCached
            }
        } ?: DeviceSpecEntity(
            modelKey = item.modelKey.ifBlank { SmartQueryEngine.normalizeModelKeyForMatch(model) },
            model = model,
            brand = item.brand.ifBlank { GsmArenaRepository.extractBrandFromModel(model) },
            deviceType = item.deviceType,
            heightMm = item.heightMm,
            widthMm = item.widthMm,
            displayInches = item.displayInches,
            cutoutType = "",
            imageUrl = resolvedItemImage,
            gsmArenaUrl = item.gsmArenaUrl,
            verifiedInches = item.displayInches.takeIf { it > 4.0 }?.toFloat(),
            verifiedHeightMm = item.heightMm.takeIf { it > 0.0 }?.toFloat(),
            verifiedWidthMm = item.widthMm.takeIf { it > 0.0 }?.toFloat()
        )

        val matchedLaunch = latestLaunchesRepository.snapshot.value.phones.firstOrNull {
            ExactModelMatcher.toCompactSearchKey(it.modelName) == ExactModelMatcher.toCompactSearchKey(model)
        }
        val launchYear = matchedLaunch?.let { lp ->
            Regex("""\b(20\d{2})\b""").find(lp.launchDateDisplay)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: lp.launchDateEpochDay.takeIf { it != Long.MIN_VALUE && it > 0L }?.let { epochDay ->
                    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                    cal.timeInMillis = epochDay * 86_400_000L
                    cal.get(java.util.Calendar.YEAR)
                }
        }
        val specWithLaunchPhoto = if (immediateSpec.imageUrl.isBlank() &&
            matchedLaunch != null &&
            GsmArenaRepository.isTrustedDeviceImageUrl(matchedLaunch.imageUrl)
        ) {
            immediateSpec.copy(imageUrl = matchedLaunch.imageUrl)
        } else {
            immediateSpec
        }

        searchAll(
            query = model,
            bypassCache = false,
            preferredGsmArenaUrl = item.gsmArenaUrl.ifBlank { null },
            preferenceOverride = preferenceOverride,
            saveHistory = saveHistory,
            initialDeviceSpec = specWithLaunchPhoto,
            fromLatestLaunches = matchedLaunch != null,
            expectedLaunchYear = launchYear
        )
    }

    /**
     * Searches the local pre-normalized catalog index (Meibo + NE-Minute) FIRST so match results
     * appear instantly. Launches GSMArena photo & spec lookup strictly AFTER the match list appears.
     */
    fun searchAll(
        query: String,
        bypassCache: Boolean = false,
        preferredGsmArenaUrl: String? = null,
        preferenceOverride: AiModelPreference? = null,
        saveHistory: Boolean = true,
        initialDeviceSpec: DeviceSpecEntity? = null,
        fromLatestLaunches: Boolean = false,
        expectedLaunchYear: Int? = null
    ) {
        val rawInput = query.trim()
        dismissAutocomplete()

        if (rawInput.isEmpty()) {
            if (_uiState.value.selectedMeiboCategoryId.isEmpty()) {
                resetAll()
            } else {
                launchCategoryFilterLookup(_uiState.value.selectedMeiboCategoryId)
            }
            return
        }

        val q = initialDeviceSpec?.model?.takeIf { it.isNotBlank() }
            ?: ExactModelMatcher.formatProperDisplayName(rawInput)

        if (saveHistory) {
            saveSearchHistoryAsync(q)
        }

        val immediateTopSpec = initialDeviceSpec ?: GsmArenaRepository.buildFallbackDeviceSpec(q)
        val snapshotBefore = _uiState.value
        val pref = preferenceOverride ?: snapshotBefore.aiModelPreference

        val parsedQueryKey = ExactModelMatcher.parseKey(q)
        val immediateModelCard = GsmArenaModelCardState(
            query = q,
            displayModelName = initialDeviceSpec?.model?.takeIf { it.isNotBlank() } ?: q,
            displayBrand = initialDeviceSpec?.brand?.takeIf { it.isNotBlank() }
                ?: ExactModelMatcher.formatBrandDisplay(parsedQueryKey.brand),
            deviceTypeLabel = if (initialDeviceSpec?.deviceType == DeviceSpecEntity.DEVICE_TYPE_TABLET) {
                "Tablet"
            } else {
                "Smartphone"
            },
            isLoading = false,
            gsmArenaSearchUrl = "",
            showViewOnGsmArenaButton = false
        )

        searchMasterJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        gsmArenaCardJob?.cancel()
        deviceSpecJob?.cancel()
        photoTimeoutJob?.cancel()
        stopGlassAiFallbackInternal(clearState = false)
        photoTimedOutForQuery = null

        // Fast-path: if pre-normalized local index is already in memory and not bypassing cache,
        // compute O(1) match list immediately on Dispatchers.Default and defer GSMArena until after!
        val preloadedIndex = catalogIndexRepository.getCurrentIndex()
        val hasWarmIndex = !preloadedIndex.isEmpty && !bypassCache
        val matchedLatestLaunch = latestLaunchesRepository.snapshot.value.phones.firstOrNull {
            ExactModelMatcher.toCompactSearchKey(it.modelName) == ExactModelMatcher.toCompactSearchKey(q)
        }
        val resolvedLaunchYear = expectedLaunchYear ?: matchedLatestLaunch?.let { lp ->
            Regex("""\b(20\d{2})\b""").find(lp.launchDateDisplay)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: lp.launchDateEpochDay.takeIf { it != Long.MIN_VALUE && it > 0L }?.let { epochDay ->
                    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                    cal.timeInMillis = epochDay * 86_400_000L
                    cal.get(java.util.Calendar.YEAR)
                }
        }
        val isLatestLaunchQuery = fromLatestLaunches || matchedLatestLaunch != null
        val requireExplicitNetworkMatch = (isLatestLaunchQuery || resolvedLaunchYear != null) &&
            (parsedQueryKey.network == ExactModelMatcher.NetworkGen.G5 ||
                parsedQueryKey.network == ExactModelMatcher.NetworkGen.G4)
        activeRequireExplicitNetworkMatch = requireExplicitNetworkMatch
        activeExpectedLaunchYear = resolvedLaunchYear

        val effectiveImmediateSpec = if (immediateTopSpec.imageUrl.isBlank() &&
            matchedLatestLaunch != null &&
            GsmArenaRepository.isTrustedDeviceImageUrl(matchedLatestLaunch.imageUrl)
        ) {
            immediateTopSpec.copy(imageUrl = matchedLatestLaunch.imageUrl)
        } else {
            immediateTopSpec
        }

        val hasInitialDetails = initialDeviceSpec != null &&
            (initialDeviceSpec.displayInches > 4.0 || !initialDeviceSpec.processor.isNullOrBlank())

        _uiState.update {
            it.copy(
                activeQuery = q,
                hasSearched = true,
                isLatestLaunchSearch = isLatestLaunchQuery,
                activeDeviceSpec = effectiveImmediateSpec,
                isSpecDetailsLoading = !hasInitialDetails,
                gsmArenaCardState = immediateModelCard.copy(
                    photoUri = effectiveImmediateSpec.imageUrl.takeIf { u -> GsmArenaRepository.isTrustedDeviceImageUrl(u) },
                    isLoading = effectiveImmediateSpec.imageUrl.isBlank()
                ),
                aiModelPreference = pref,
                mergedGlassGroups = if (hasWarmIndex) it.mergedGlassGroups else emptyList(),
                aiState = if (hasWarmIndex) {
                    it.aiState
                } else {
                    AiResponseUiState.Loading(
                        query = q,
                        stageAiName = "Compatible Glass",
                        stageSubtitle = "Searching catalogs for \"$q\"..."
                    )
                },
                isMeiboLoading = !hasWarmIndex,
                meiboError = null,
                isNEMinuteLoading = !hasWarmIndex,
                neMinuteError = null,
                glassFallback = GlassAiFallbackState()
            )
        }

        searchMasterJob = viewModelScope.launch(Dispatchers.Default + safeHandler) {
            val outcome = try {
                catalogIndexRepository.searchLocalInstantOrFetch(
                    query = q,
                    meiboCategoryId = "",
                    forceRefresh = bypassCache,
                    requireExplicitNetworkMatch = requireExplicitNetworkMatch
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(UNIFIED_VM_TAG, "Catalog search failed for '$q': ${t.message}")
                CatalogSearchOutcome(
                    query = q,
                    matchedModels = emptyList(),
                    meiboProducts = emptyList(),
                    neMinuteItems = emptyList(),
                    fromMeiboCount = 0,
                    fromNeMinuteCount = 0,
                    latencyMs = 1L,
                    hasCatalogData = !catalogIndexRepository.getCurrentIndex().isEmpty
                )
            }

            val dualModels = catalogIndexRepository.getCurrentIndex().dualNetworkModels
            val mergedGroups = GlassGroupMerger.mergeGroups(
                query = q,
                meiboProducts = outcome.meiboProducts,
                neMinuteItems = outcome.neMinuteItems,
                dualNetworkModels = dualModels
            )

            val compatResponse = aiRepository.buildResponseFromOutcome(
                rawInput = q,
                outcome = outcome,
                existingHeroSpec = immediateTopSpec
            )

            // Emit merged glass groups FIRST (never delayed by photo/specs)
            _uiState.update { state ->
                if (!state.activeQuery.equals(q, ignoreCase = true)) return@update state
                state.copy(
                    mergedGlassGroups = mergedGroups,
                    aiState = AiResponseUiState.Success(compatResponse),
                    meiboProducts = outcome.meiboProducts,
                    meiboResolution = SearchResolutionInfo(q, q, null),
                    isMeiboLoading = false,
                    meiboError = if (!outcome.hasCatalogData && outcome.meiboProducts.isEmpty()) {
                        "NETWORK_IP_ISSUE"
                    } else null,
                    neMinuteItems = outcome.neMinuteItems,
                    neMinuteResolution = SearchResolutionInfo(q, q, null),
                    isNEMinuteLoading = false,
                    neMinuteError = if (!outcome.hasCatalogData && outcome.neMinuteItems.isEmpty()) {
                        "NETWORK_IP_ISSUE"
                    } else null
                )
            }

            // Launch GSMArena photo & specs lookup strictly AFTER compatible models appear
            val resolvedBrandHint = inferResolvedBrandHint(q, outcome)
            val fetchQuery = if (resolvedBrandHint != null && GsmArenaRepository.extractBrandFromModel(q).isBlank()) {
                "$resolvedBrandHint $q"
            } else {
                q
            }
            launchDeviceSpecLookup(
                query = q,
                preferredDetailUrl = preferredGsmArenaUrl,
                bypassCache = bypassCache,
                resolvedBrandHint = resolvedBrandHint,
                expectedLaunchYear = resolvedLaunchYear
            )
            launchGsmArenaCardLookup(
                activeQuery = q,
                fetchQuery = fetchQuery,
                expectedLaunchYear = resolvedLaunchYear
            )

            // Automatically run the 6-prompt Google Glass Check when catalogs have NO shared models
            // (both 0 groups and single-model cards showing "No other shared models").
            if (GlassAiFallbackEngine.shouldTriggerFallback(mergedGroups)) {
                startGlassAiFallback(query = q, forceRefresh = bypassCache)
            }
        }
    }

    /**
     * Infers the device brand from exact Meibo / NE-Minute catalog hits when the user searched a
     * bare model code like `"T5"` or `"Y04"` so the GSMArena `res.php3` scraper can retry with
     * `"Vivo T5"` or `"Vivo Y04"` automatically.
     */
    private fun inferResolvedBrandHint(query: String, outcome: CatalogSearchOutcome): String? {
        if (GsmArenaRepository.extractBrandFromModel(query).isNotBlank()) return null

        val allMatchedCandidates = buildList {
            outcome.meiboProducts.forEach { addAll(it.mobiles) }
            outcome.neMinuteItems.forEach { item ->
                addAll(item.compatibleDevices)
                item.deviceGroups.forEach { g -> addAll(g.devices) }
            }
            addAll(outcome.matchedModels)
        }
        for (cand in allMatchedCandidates) {
            if (!SmartQueryEngine.matchesExactModelVariant(cand, query)) continue
            val brand = GsmArenaRepository.extractBrandFromModel(cand)
            if (brand.isNotBlank()) return brand
        }
        return null
    }

    private fun launchDeviceSpecLookup(
        query: String,
        preferredDetailUrl: String?,
        bypassCache: Boolean,
        resolvedBrandHint: String?,
        expectedLaunchYear: Int? = null
    ) {
        deviceSpecJob?.cancel()
        deviceSpecJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            _uiState.update { state ->
                if (!state.activeQuery.equals(query, ignoreCase = true)) return@update state
                val alreadyDetailed = state.activeDeviceSpec?.toBasicDeviceSpec()?.hasMoreDetails() == true
                state.copy(isSpecDetailsLoading = !alreadyDetailed || bypassCache)
            }
            try {
                val resolvedSpec = gsmArenaRepository.getOrFetchDeviceSpec(
                    query = query,
                    preferredDetailUrl = preferredDetailUrl,
                    forceRefresh = bypassCache,
                    resolvedBrandHint = resolvedBrandHint
                ) ?: return@launch

                if (!GsmArenaModelCardRepository.isCompatibleLaunchYear(
                        expectedLaunchYear = expectedLaunchYear,
                        candidateLaunchDate = resolvedSpec.launchDate,
                        candidateName = resolvedSpec.model
                    )
                ) {
                    return@launch
                }

                // Only update the top device photo & specs card; never merge twin/alias models
                // into compatibility search results.
                _uiState.update { state ->
                    if (!state.activeQuery.equals(query, ignoreCase = true)) return@update state
                    val currentCard = state.gsmArenaCardState
                    val resolvedPhoto = currentCard.photoUri?.takeIf { it.isNotBlank() }
                        ?: resolvedSpec.imageUrl.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                    val updatedCard = currentCard.copy(
                        displayModelName = resolvedSpec.model.takeIf { it.isNotBlank() }
                            ?: currentCard.displayModelName,
                        displayBrand = resolvedSpec.brand.takeIf { it.isNotBlank() }
                            ?: currentCard.displayBrand,
                        deviceTypeLabel = resolvedSpec.formattedDeviceTypeLabel(),
                        photoUri = resolvedPhoto,
                        isLoading = if (resolvedPhoto != null) false else currentCard.isLoading
                    )
                    state.copy(
                        activeDeviceSpec = resolvedSpec,
                        isSpecDetailsLoading = false,
                        gsmArenaCardState = updatedCard
                    )
                }
            } finally {
                _uiState.update { state ->
                    if (!state.activeQuery.equals(query, ignoreCase = true)) return@update state
                    val nextLoading = if (gsmArenaCardJob?.isActive == true && state.gsmArenaCardState.photoUri.isNullOrBlank()) {
                        state.gsmArenaCardState.isLoading
                    } else {
                        false
                    }
                    state.copy(
                        isSpecDetailsLoading = false,
                        gsmArenaCardState = if (nextLoading != state.gsmArenaCardState.isLoading) {
                            state.gsmArenaCardState.copy(isLoading = nextLoading)
                        } else {
                            state.gsmArenaCardState
                        }
                    )
                }
            }
        }
    }

    private fun startPhotoLoadingTimeout(activeQuery: String) {
        photoTimeoutJob?.cancel()
        photoTimedOutForQuery = null
        photoTimeoutJob = viewModelScope.launch(Dispatchers.Default + safeHandler) {
            delay(photoLoadingTimeoutMs)
            photoTimedOutForQuery = activeQuery
            _uiState.update { state ->
                if (!state.activeQuery.equals(activeQuery, ignoreCase = true)) return@update state
                val currentCard = state.gsmArenaCardState
                val hasPhoto = !currentCard.photoUri.isNullOrBlank() ||
                    !state.activeDeviceSpec?.imageUrl.isNullOrBlank()
                if (hasPhoto || !currentCard.isLoading) {
                    state
                } else {
                    state.copy(
                        gsmArenaCardState = currentCard.copy(
                            isLoading = false,
                            showViewOnGsmArenaButton = true
                        )
                    )
                }
            }
        }
    }

    private fun launchGsmArenaCardLookup(
        activeQuery: String,
        fetchQuery: String = activeQuery,
        expectedLaunchYear: Int? = null
    ) {
        gsmArenaCardJob?.cancel()
        startPhotoLoadingTimeout(activeQuery)
        gsmArenaCardJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            gsmArenaModelCardRepository.loadModelCard(fetchQuery) { cardState ->
                _uiState.update { state ->
                    if (!state.activeQuery.equals(activeQuery, ignoreCase = true)) return@update state
                    val activeSpec = state.activeDeviceSpec
                    val fallbackPhoto = activeSpec?.imageUrl
                        ?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                    val cardMatchesGeneration = cardState.specs == null ||
                        GsmArenaModelCardRepository.isCompatibleLaunchYear(
                            expectedLaunchYear = expectedLaunchYear,
                            candidateLaunchDate = cardState.specs.launchDate,
                            candidateName = cardState.displayModelName
                        )
                    if (!cardMatchesGeneration) {
                        val safePhoto = fallbackPhoto
                        if (safePhoto != null) {
                            photoTimeoutJob?.cancel()
                        }
                        return@update state.copy(
                            gsmArenaCardState = state.gsmArenaCardState.copy(
                                photoUri = safePhoto,
                                isLoading = false,
                                showViewOnGsmArenaButton = safePhoto == null
                            )
                        )
                    }
                    val mergedPhoto = if (expectedLaunchYear != null && !fallbackPhoto.isNullOrBlank()) {
                        // Prefer verified Beebom launch photo over ambiguous GSMArena card match
                        fallbackPhoto
                    } else {
                        cardState.photoUri?.takeIf { it.isNotBlank() } ?: fallbackPhoto
                    }
                    if (mergedPhoto != null) {
                        photoTimeoutJob?.cancel()
                    }
                    val hasGsmSpecs = cardState.specs != null
                    val timedOut = photoTimedOutForQuery.equals(activeQuery, ignoreCase = true)
                    val stillWaitingForFallback = !timedOut &&
                        !cardState.isLoading &&
                        mergedPhoto == null &&
                        deviceSpecJob?.isActive == true
                    val mergedCard = cardState.copy(
                        query = activeQuery,
                        displayModelName = if (hasGsmSpecs && expectedLaunchYear == null) {
                            cardState.displayModelName
                        } else {
                            activeSpec?.model?.takeIf { it.isNotBlank() } ?: cardState.displayModelName
                        },
                        displayBrand = if (hasGsmSpecs) {
                            cardState.displayBrand
                        } else {
                            activeSpec?.brand?.takeIf { it.isNotBlank() } ?: cardState.displayBrand
                        },
                        deviceTypeLabel = if (hasGsmSpecs) {
                            cardState.deviceTypeLabel
                        } else {
                            activeSpec?.formattedDeviceTypeLabel() ?: cardState.deviceTypeLabel
                        },
                        photoUri = mergedPhoto,
                        isLoading = !timedOut && (cardState.isLoading || stillWaitingForFallback) && mergedPhoto == null,
                        showViewOnGsmArenaButton = (cardState.showViewOnGsmArenaButton || timedOut) && mergedPhoto == null
                    )
                    state.copy(gsmArenaCardState = mergedCard)
                }
            }
        }
    }

    private fun launchCategoryFilterLookup(categoryId: String) {
        meiboJob?.cancel()
        meiboJob = viewModelScope.launch(Dispatchers.Default + safeHandler) {
            val index = catalogIndexRepository.ensureLocalIndexLoaded()
            val items = if (!index.isEmpty) {
                index.filterMeiboByCategory(categoryId)
            } else {
                _uiState.update { it.copy(isMeiboLoading = true, meiboError = null) }
                val refreshed = catalogIndexRepository.refreshBothCatalogsInParallel(force = false)
                refreshed.filterMeiboByCategory(categoryId)
            }
            _uiState.update {
                it.copy(
                    meiboProducts = items,
                    meiboResolution = null,
                    isMeiboLoading = false,
                    meiboError = null
                )
            }
        }
    }

    fun selectMeiboCategory(categoryId: String) {
        val current = _uiState.value
        val nextId = if (current.selectedMeiboCategoryId == categoryId) "" else categoryId
        _uiState.update {
            it.copy(
                selectedMeiboCategoryId = nextId,
                selectedCatalogTab = CatalogApiTab.MEIBO
            )
        }

        val q = current.activeQuery.trim()
        if (q.isNotEmpty()) {
            searchMasterJob?.cancel()
            searchMasterJob = viewModelScope.launch(Dispatchers.Default + safeHandler) {
                val outcome = catalogIndexRepository.searchLocalInstantOrFetch(
                    query = q,
                    meiboCategoryId = nextId,
                    forceRefresh = false,
                    requireExplicitNetworkMatch = activeRequireExplicitNetworkMatch
                )
                _uiState.update { state ->
                    if (!state.activeQuery.equals(q, ignoreCase = true)) return@update state
                    state.copy(
                        meiboProducts = outcome.meiboProducts,
                        isMeiboLoading = false,
                        meiboError = null
                    )
                }
            }
        } else if (nextId.isNotEmpty()) {
            launchCategoryFilterLookup(nextId)
        } else {
            meiboJob?.cancel()
            _uiState.update {
                it.copy(
                    meiboProducts = emptyList(),
                    meiboResolution = null,
                    isMeiboLoading = false,
                    meiboError = null
                )
            }
        }
    }

    fun retryAi() {
        val state = _uiState.value
        val q = state.activeQuery.trim()
        if (q.isEmpty()) return
        searchAll(query = q, bypassCache = true, saveHistory = false)
    }

    fun retryMeibo() {
        val state = _uiState.value
        if (state.activeQuery.isNotBlank()) {
            searchAll(query = state.activeQuery, bypassCache = true, saveHistory = false)
        } else if (state.selectedMeiboCategoryId.isNotEmpty()) {
            meiboJob?.cancel()
            meiboJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
                _uiState.update { it.copy(isMeiboLoading = true, meiboError = null) }
                val refreshed = catalogIndexRepository.refreshBothCatalogsInParallel(force = true)
                _uiState.update {
                    it.copy(
                        meiboProducts = refreshed.filterMeiboByCategory(state.selectedMeiboCategoryId),
                        isMeiboLoading = false,
                        meiboError = null
                    )
                }
            }
        }
    }

    fun retryNEMinute() {
        val q = _uiState.value.activeQuery.trim()
        if (q.isNotEmpty()) {
            searchAll(query = q, bypassCache = true, saveHistory = false)
        }
    }

    fun refreshAll() {
        meiboRepository.clearProductCache()
        neMinuteScraper.clearCache()
        aiRepository.clearCache()
        SmartQueryEngine.clearResolvedCache()

        val state = _uiState.value
        val q = state.activeQuery.trim()
        if (q.isNotEmpty()) {
            searchAll(query = q, bypassCache = true, saveHistory = false)
        } else if (state.selectedMeiboCategoryId.isNotEmpty()) {
            retryMeibo()
        } else {
            catalogRefreshJob?.cancel()
            catalogRefreshJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
                catalogIndexRepository.refreshBothCatalogsInParallel(force = true)
            }
        }
    }

    fun startGlassAiFallback(
        query: String = _uiState.value.activeQuery,
        forceRefresh: Boolean = false,
        resumeFromIndex: Int = 0,
        reuseCurrentPageFirst: Boolean = false
    ) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return

        if (!forceRefresh && resumeFromIndex == 0) {
            GlassAiFallbackEngine.getCachedSession(cleanQuery)?.let { cached ->
                _uiState.update { state ->
                    if (!state.activeQuery.equals(cleanQuery, ignoreCase = true)) return@update state
                    state.copy(
                        glassFallback = GlassAiFallbackState(
                            query = cleanQuery,
                            isRunning = false,
                            hasCompleted = true,
                            fromSessionCache = true,
                            totalSteps = cached.roundSpecs.size.coerceAtLeast(GlassAiFallbackEngine.TOTAL_PROMPTS),
                            completedSteps = cached.completedSteps,
                            roundSpecs = cached.roundSpecs,
                            stepStatuses = cached.stepStatuses,
                            stepGains = cached.stepGains,
                            progress = 1f,
                            models = cached.models,
                            sources = cached.sources,
                            statusText = "Session cache • ${cached.models.size} match${if (cached.models.size == 1) "" else "es"}"
                        )
                    )
                }
                return
            }
        }

        if (!NetworkMonitor.isValidatedInternetAvailable(appContext)) {
            _uiState.update { state ->
                if (!state.activeQuery.equals(cleanQuery, ignoreCase = true)) return@update state
                state.copy(
                    glassFallback = state.glassFallback.copy(
                        query = cleanQuery,
                        isRunning = false,
                        isOfflineBlocked = true,
                        statusText = "Offline — connect to run Google Glass Check"
                    )
                )
            }
            return
        }

        val currentFallback = if (resumeFromIndex > 0) {
            _uiState.value.glassFallback
        } else {
            GlassAiFallbackState(query = cleanQuery)
        }
        val specHint = GlassAiFallbackEngine.buildGlassSpecHint(
            spec = _uiState.value.selectedDeviceSpec,
            launchYear = activeExpectedLaunchYear
        )

        glassFallbackJob?.cancel()
        glassFallbackJob = viewModelScope.launch(Dispatchers.Default + safeHandler) {
            GlassAiFallbackEngine.runFallbackSweep(
                context = appContext,
                query = cleanQuery,
                specHint = specHint,
                initialState = currentFallback,
                startFromIndex = resumeFromIndex,
                reuseCurrentPageFirst = reuseCurrentPageFirst,
                onStateUpdate = { updated ->
                    _uiState.update { state ->
                        if (!state.activeQuery.equals(cleanQuery, ignoreCase = true)) return@update state
                        state.copy(glassFallback = updated)
                    }
                },
                onCancelledExternal = {
                    glassFallbackJob?.cancel()
                    _uiState.update { state ->
                        if (!state.glassFallback.isRunning && !state.glassFallback.showCaptchaSheet) state
                        else state.copy(
                            glassFallback = state.glassFallback.copy(
                                isRunning = false,
                                showCaptchaSheet = false,
                                statusText = if (state.glassFallback.models.isNotEmpty()) {
                                    "Paused • ${state.glassFallback.models.size} found"
                                } else {
                                    "Paused"
                                }
                            )
                        )
                    }
                }
            )
        }
    }

    fun stopGlassAiFallback() {
        stopGlassAiFallbackInternal(clearState = false)
        _uiState.update { state ->
            val fb = state.glassFallback
            if (!fb.isRunning && !fb.showCaptchaSheet) return@update state
            state.copy(
                glassFallback = fb.copy(
                    isRunning = false,
                    showCaptchaSheet = false,
                    isPausedBlocked = false,
                    hasCompleted = fb.models.isNotEmpty(),
                    statusText = if (fb.models.isNotEmpty()) {
                        "Stopped • ${fb.models.size} match${if (fb.models.size == 1) "" else "es"}"
                    } else {
                        "Stopped • Tap Retry to check again"
                    }
                )
            )
        }
    }

    private fun stopGlassAiFallbackInternal(clearState: Boolean) {
        glassFallbackJob?.cancel()
        glassFallbackJob = null
        if (AiModeWebViewPool.isOwnedBy(GlassAiFallbackEngine.OWNER_TAG)) {
            runCatching { AiModeWebViewPool.returnLaneToRootHost(0) }
            runCatching { AiModeWebViewPool.releaseSweep(GlassAiFallbackEngine.OWNER_TAG) }
            runCatching { AiModeWebViewPool.stopAll() }
        }
        if (clearState) {
            _uiState.update { it.copy(glassFallback = GlassAiFallbackState()) }
        }
    }

    fun openGlassCaptchaSheet() {
        _uiState.update { state ->
            if (!state.glassFallback.isPausedBlocked) state
            else state.copy(glassFallback = state.glassFallback.copy(showCaptchaSheet = true))
        }
    }

    fun dismissGlassCaptchaSheet() {
        runCatching { AiModeWebViewPool.returnLaneToRootHost(_uiState.value.glassFallback.activeLaneIndex) }
        _uiState.update { state ->
            state.copy(glassFallback = state.glassFallback.copy(showCaptchaSheet = false))
        }
    }

    fun continueAfterGlassCaptcha() {
        val fb = _uiState.value.glassFallback
        if (fb.query.isBlank()) return
        AiModeWebViewPool.markCaptchaSolved()
        runCatching { AiModeWebViewPool.returnLaneToRootHost(fb.activeLaneIndex) }
        _uiState.update { state ->
            state.copy(glassFallback = state.glassFallback.copy(showCaptchaSheet = false, isPausedBlocked = false))
        }
        startGlassAiFallback(
            query = fb.query,
            forceRefresh = true,
            resumeFromIndex = fb.pausedAtIndex.coerceIn(0, (fb.totalSteps - 1).coerceAtLeast(0)),
            reuseCurrentPageFirst = true
        )
    }

    fun skipGlassCaptchaAndFinish() {
        val fb = _uiState.value.glassFallback
        runCatching { AiModeWebViewPool.returnLaneToRootHost(fb.activeLaneIndex) }
        runCatching { AiModeWebViewPool.releaseSweep(GlassAiFallbackEngine.OWNER_TAG) }
        _uiState.update { state ->
            state.copy(
                glassFallback = state.glassFallback.copy(
                    isRunning = false,
                    isPausedBlocked = false,
                    showCaptchaSheet = false,
                    hasCompleted = true,
                    progress = 1f,
                    statusText = if (fb.models.isNotEmpty()) {
                        "Shown • ${fb.models.size} match${if (fb.models.size == 1) "" else "es"}"
                    } else {
                        "Skipped verification • Tap Retry anytime"
                    }
                )
            )
        }
    }

    override fun onCleared() {
        stopGlassAiFallbackInternal(clearState = false)
        super.onCleared()
    }

    fun resetAll() {
        searchMasterJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        autocompleteJob?.cancel()
        gsmArenaCardJob?.cancel()
        deviceSpecJob?.cancel()
        photoTimeoutJob?.cancel()
        stopGlassAiFallbackInternal(clearState = true)
        photoTimedOutForQuery = null
        activeRequireExplicitNetworkMatch = false
        activeExpectedLaunchYear = null
        val current = _uiState.value
        _uiState.value = UnifiedSearchUiState(
            meiboCategories = current.meiboCategories,
            aiModelPreference = current.aiModelPreference,
            autocompleteDeviceFilter = current.autocompleteDeviceFilter
        )
    }
}
