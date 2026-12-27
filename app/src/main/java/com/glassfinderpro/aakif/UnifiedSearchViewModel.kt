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
    val neMinuteError: String? = null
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

    /** Room-backed recent searches (up to 25 unique entries, newest first). */
    val recentSearches: StateFlow<List<RecentSearch>> = searchDao.getRecentSearches()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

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

    @Volatile
    private var photoTimedOutForQuery: String? = null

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
                    val outcome = index.search(rawQuery = q, meiboCategoryId = "")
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
                            neMinuteError = null
                        )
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

    private fun saveSearchHistoryAsync(cleanModelName: String) {
        val clean = cleanModelName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            searchDao.insertSearch(
                RecentSearch(
                    query = clean,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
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
        val labels = catalogIndexRepository.getCurrentIndex().allCleanLabels
        if (labels.isEmpty()) return emptyList()
        val out = ArrayList<AutocompletePhoneItem>(limit)
        for (label in labels) {
            val brand = GsmArenaRepository.extractBrandFromModel(label)
            if (GlassGroupMerger.matchesTypedQuery(label, brand, typedQuery)) {
                out.add(
                    AutocompletePhoneItem(
                        modelKey = SmartQueryEngine.normalizeModelKeyForMatch(label),
                        model = label,
                        brand = brand,
                        imageUrl = "",
                        isCached = true
                    )
                )
                if (out.size >= limit * 2) break
            }
        }
        return out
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

        searchAll(
            query = model,
            bypassCache = false,
            preferredGsmArenaUrl = item.gsmArenaUrl.ifBlank { null },
            preferenceOverride = preferenceOverride,
            saveHistory = saveHistory,
            initialDeviceSpec = immediateSpec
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
        fromLatestLaunches: Boolean = false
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
        photoTimedOutForQuery = null

        // Fast-path: if pre-normalized local index is already in memory and not bypassing cache,
        // compute O(1) match list immediately on Dispatchers.Default and defer GSMArena until after!
        val preloadedIndex = catalogIndexRepository.getCurrentIndex()
        val hasWarmIndex = !preloadedIndex.isEmpty && !bypassCache
        val isLatestLaunchQuery = fromLatestLaunches ||
            latestLaunchesRepository.snapshot.value.phones.any {
                ExactModelMatcher.isExactMatch(it.modelName, q)
            }

        val hasInitialDetails = initialDeviceSpec != null &&
            (initialDeviceSpec.displayInches > 4.0 || !initialDeviceSpec.processor.isNullOrBlank())

        _uiState.update {
            it.copy(
                activeQuery = q,
                hasSearched = true,
                isLatestLaunchSearch = isLatestLaunchQuery,
                activeDeviceSpec = immediateTopSpec,
                isSpecDetailsLoading = !hasInitialDetails,
                gsmArenaCardState = immediateModelCard.copy(
                    photoUri = immediateTopSpec.imageUrl.takeIf { u -> GsmArenaRepository.isTrustedDeviceImageUrl(u) },
                    isLoading = immediateTopSpec.imageUrl.isBlank()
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
                neMinuteError = null
            )
        }

        searchMasterJob = viewModelScope.launch(Dispatchers.Default + safeHandler) {
            val outcome = try {
                catalogIndexRepository.searchLocalInstantOrFetch(
                    query = q,
                    meiboCategoryId = "",
                    forceRefresh = bypassCache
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
                resolvedBrandHint = resolvedBrandHint
            )
            launchGsmArenaCardLookup(
                activeQuery = q,
                fetchQuery = fetchQuery
            )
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
        resolvedBrandHint: String?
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

    private fun launchGsmArenaCardLookup(activeQuery: String, fetchQuery: String = activeQuery) {
        gsmArenaCardJob?.cancel()
        startPhotoLoadingTimeout(activeQuery)
        gsmArenaCardJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            gsmArenaModelCardRepository.loadModelCard(fetchQuery) { cardState ->
                _uiState.update { state ->
                    if (!state.activeQuery.equals(activeQuery, ignoreCase = true)) return@update state
                    val activeSpec = state.activeDeviceSpec
                    val fallbackPhoto = activeSpec?.imageUrl
                        ?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                    val mergedPhoto = cardState.photoUri?.takeIf { it.isNotBlank() } ?: fallbackPhoto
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
                        displayModelName = if (hasGsmSpecs) {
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
                    forceRefresh = false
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

    fun resetAll() {
        searchMasterJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        autocompleteJob?.cancel()
        gsmArenaCardJob?.cancel()
        deviceSpecJob?.cancel()
        photoTimeoutJob?.cancel()
        photoTimedOutForQuery = null
        val current = _uiState.value
        _uiState.value = UnifiedSearchUiState(
            meiboCategories = current.meiboCategories,
            aiModelPreference = current.aiModelPreference,
            autocompleteDeviceFilter = current.autocompleteDeviceFilter
        )
    }
}
