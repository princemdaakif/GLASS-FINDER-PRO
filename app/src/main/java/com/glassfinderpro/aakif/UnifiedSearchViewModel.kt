package com.glassfinderpro.aakif

import android.app.Application
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    // Top Basic Device Spec Overview (shown immediately on both Select and Submit)
    val activeDeviceSpec: DeviceSpecEntity? = null,
    // Direct GSMArena Top Model Card (loaded in background & cached permanently on device)
    val gsmArenaCardState: GsmArenaModelCardState = GsmArenaModelCardState(),
    // Live GSMArena Autocomplete (up to 25 dynamic Phone & Tablet items)
    val autocompleteSuggestions: List<AutocompletePhoneItem> = emptyList(),
    val autocompleteDeviceFilter: DeviceTypeFilter = DeviceTypeFilter.ALL,
    val isLiveAutocompleteLoading: Boolean = false,
    val showAutocompleteDropdown: Boolean = false,
    // Top Section: Glass Finder AI Response & Device Spec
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
        get() = hasSearched || selectedMeiboCategoryId.isNotEmpty()

    val selectedDeviceSpec: DeviceSpec?
        get() = activeDeviceSpec?.toBasicDeviceSpec()
}

/**
 * Single unified ViewModel orchestrating concurrent searches across:
 *   1. Top Section: Live GSMArena Device Spec + Glass Finder AI Response
 *   2. Bottom 2-Tab Switcher:
 *      - Tab 1: Meibo Catalog API (WeilitelRepository)
 *      - Tab 2: NE-Minute Catalog API (NEMinuteScraper)
 *
 * Also drives 100% live GSMArena Phone + Tablet autocomplete (85ms debounce, up to 25 items),
 * persists the 25 most recent searches in Room (`SearchDao`), and maintains the in-memory model
 * index for Rambler Voice Search.
 */
class UnifiedSearchViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val aiRepository by lazy { AiResponseRepository(appContext) }
    private val meiboRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }
    private val gsmArenaRepository by lazy { GsmArenaRepository.getInstance(appContext) }
    private val gsmArenaCardRepository by lazy { GsmArenaModelCardRepository.getInstance(appContext) }
    private val searchDao by lazy { AppDatabase.getDatabase(appContext).searchDao() }

    private val meiboCache = object : LruCache<String, SearchResolutionResult<ProductItem>>(48) {}
    private val neMinuteCache = object : LruCache<String, SearchResolutionResult<NEMinuteItem>>(48) {}

    /** Combined in-memory model catalog for Rambler Voice Search hypothesis resolution. */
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
    private var specJob: Job? = null
    private var aiJob: Job? = null
    private var meiboJob: Job? = null
    private var neMinuteJob: Job? = null
    private var catalogSynthesisJob: Job? = null
    private var specUpgradeJob: Job? = null
    private var gsmArenaCardJob: Job? = null
    private var autocompleteJob: Job? = null

    @Volatile
    private var lastUpgradeCandidateKey: String = ""

    init {
        hydrateCacheThenRefreshInBackground()
    }

    private fun hydrateCacheThenRefreshInBackground() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            coroutineScope {
                val diskCacheWarmupJob = async {
                    NetworkHelper.initDiskCache(appContext)
                }
                val cleanupJob = async {
                    gsmArenaRepository.purgeLegacyOfflineSeedsOnce()
                }
                val diskCatsJob = async {
                    val memCats = meiboRepository.getCachedCategories()
                    if (!memCats.isNullOrEmpty()) {
                        _uiState.update { it.copy(meiboCategories = memCats) }
                    } else {
                        val cachedCats = meiboRepository.loadCategoriesFromDisk(appContext)
                        if (cachedCats.isNotEmpty() && _uiState.value.meiboCategories.isEmpty()) {
                            _uiState.update { it.copy(meiboCategories = cachedCats) }
                        }
                    }
                }
                val diskProductsJob = async {
                    val cachedProducts = meiboRepository.loadProductsSnapshotFromDisk(appContext)
                    if (cachedProducts.isNotEmpty()) {
                        cachedProducts.forEach { indexedModels.addAll(it.mobiles) }
                    }
                }
                diskCacheWarmupJob.await()
                cleanupJob.await()
                diskCatsJob.await()
                diskProductsJob.await()
            }

            try {
                val freshCats = meiboRepository.fetchCategories(forceRefresh = true, context = appContext)
                if (freshCats.isNotEmpty()) {
                    _uiState.update { it.copy(meiboCategories = freshCats) }
                    meiboRepository.saveCategoriesToDisk(appContext, freshCats)
                }
            } catch (e: Exception) {
                if (_uiState.value.meiboCategories.isEmpty()) {
                    Log.w(UNIFIED_VM_TAG, "Background category fetch failed: ${e.localizedMessage}")
                }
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

    fun buildExternalAiPrompt(query: String): String = aiRepository.buildExternalAiPrompt(query)

    fun getVoiceSearchCatalogSnapshot(): Set<String> {
        val state = _uiState.value
        val out = LinkedHashSet<String>(indexedModels.size + 32)
        out.addAll(indexedModels)
        state.meiboProducts.forEach { out.addAll(it.mobiles) }
        state.neMinuteItems.forEach { item ->
            out.addAll(item.compatibleDevices)
            item.deviceGroups.forEach { g -> out.addAll(g.devices) }
        }
        recentSearches.value.forEach { out.add(it.query) }
        return out
    }

    /**
     * Fast, race-free 100% live GSMArena autocomplete:
     * 1. Cancels any in-flight autocomplete job immediately on every keystroke.
     * 2. Immediately surfaces any previously searched/cached Room match (`CACHED` badge).
     * 3. After a crisp 85ms debounce, fetches up to 25 live Phone & Tablet devices dynamically
     *    from GSMArena (`LIVE` badge) and merges them cleanly without flickering.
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
            // Instant check of user's previously looked-up devices in Room (zero pre-bundled lists)
            val cachedHits = gsmArenaRepository.searchCachedAutocomplete(
                query = trimmed,
                limit = 10,
                filter = DeviceTypeFilter.ALL
            )

            _uiState.update { state ->
                val displayNow = if (cachedHits.isNotEmpty()) cachedHits else state.autocompleteSuggestions
                state.copy(
                    autocompleteSuggestions = displayNow,
                    isLiveAutocompleteLoading = isOnline,
                    showAutocompleteDropdown = displayNow.isNotEmpty() || isOnline
                )
            }

            if (!isOnline) {
                _uiState.update {
                    it.copy(
                        autocompleteSuggestions = cachedHits,
                        isLiveAutocompleteLoading = false,
                        showAutocompleteDropdown = cachedHits.isNotEmpty()
                    )
                }
                return@launch
            }

            // Crisp 85ms debounce before querying live GSMArena
            delay(85L)

            val liveHits = try {
                gsmArenaRepository.searchLiveAutocomplete(trimmed, limit = 25)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }

            val merged = LinkedHashMap<String, AutocompletePhoneItem>(cachedHits.size + liveHits.size)
            cachedHits.forEach { merged[it.modelKey] = it }
            liveHits.forEach { live ->
                val existing = merged[live.modelKey]
                if (existing == null) {
                    merged[live.modelKey] = live
                } else {
                    merged[live.modelKey] = existing.copy(
                        imageUrl = existing.imageUrl.ifBlank { live.imageUrl },
                        gsmArenaUrl = existing.gsmArenaUrl.ifBlank { live.gsmArenaUrl },
                        displayInches = if (existing.displayInches > 4.0) existing.displayInches else live.displayInches,
                        specSnippet = existing.specSnippet.ifBlank { live.specSnippet }
                    )
                }
            }

            val ranked = gsmArenaRepository.rankAutocompleteItems(
                items = merged.values.toList(),
                rawQuery = trimmed,
                limit = 25
            )
            _uiState.update {
                it.copy(
                    autocompleteSuggestions = ranked,
                    isLiveAutocompleteLoading = false,
                    showAutocompleteDropdown = ranked.isNotEmpty()
                )
            }
        }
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

    /**
     * Immediately populates the Top Basic Device Spec Card from the selected dropdown item at 0ms,
     * saves to Room search history, and launches full live GSMArena spec + AI + Meibo + NE-Minute concurrently.
     */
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
     * Single Search Triggers All Engines Simultaneously via coroutineScope { async ... }:
     *   - Top Spec Card: Immediate Basic Device Spec + Live GSMArena Device Spec upgrade
     *   - Top AI Card: Glass Finder AI Consensus (Meibo + NE-Minute + GSMArena)
     *   - Bottom Tab 1: Meibo Catalog API
     *   - Bottom Tab 2: NE-Minute Catalog API
     * Saves every submitted/selected query to Room Recent Search History (25 unique entries).
     */
    fun searchAll(
        query: String,
        bypassCache: Boolean = false,
        preferredGsmArenaUrl: String? = null,
        preferenceOverride: AiModelPreference? = null,
        saveHistory: Boolean = true,
        initialDeviceSpec: DeviceSpecEntity? = null
    ) {
        val q = query.trim()
        dismissAutocomplete()

        if (q.isEmpty()) {
            if (_uiState.value.selectedMeiboCategoryId.isEmpty()) {
                resetAll()
            } else {
                launchMeiboLookup(query = "", categoryId = _uiState.value.selectedMeiboCategoryId, bypassCache = bypassCache)
            }
            return
        }

        if (saveHistory) {
            saveSearchHistoryAsync(q)
        }

        val immediateTopSpec = initialDeviceSpec ?: GsmArenaRepository.buildFallbackDeviceSpec(q)
        val initialImageUrl = initialDeviceSpec?.imageUrl?.takeIf { it.isNotBlank() }
        val snapshotBefore = _uiState.value
        val pref = preferenceOverride ?: snapshotBefore.aiModelPreference
        val currentCategoryId = snapshotBefore.selectedMeiboCategoryId
        val immediateModelCard = GsmArenaModelCardState(
            query = q,
            displayModelName = initialDeviceSpec?.model?.takeIf { it.isNotBlank() } ?: q,
            displayBrand = initialDeviceSpec?.brand?.takeIf { it.isNotBlank() }
                ?: GsmArenaModelCardRepository.extractLeadingBrandDisplay(q),
            deviceTypeLabel = if (initialDeviceSpec?.deviceType == DeviceSpecEntity.DEVICE_TYPE_TABLET) {
                "Tablet"
            } else {
                "Smartphone"
            },
            isLoading = true,
            gsmArenaSearchUrl = GsmArenaModelCardRepository.buildSearchPageUrl(q),
            showViewOnGsmArenaButton = false
        )
        _uiState.update {
            it.copy(
                activeQuery = q,
                hasSearched = true,
                activeDeviceSpec = immediateTopSpec,
                gsmArenaCardState = immediateModelCard,
                aiModelPreference = pref
            )
        }

        searchMasterJob?.cancel()
        specJob?.cancel()
        aiJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        catalogSynthesisJob?.cancel()
        specUpgradeJob?.cancel()
        gsmArenaCardJob?.cancel()
        lastUpgradeCandidateKey = ""

        // Background GSMArena photo & spec fetch (strictly one request at a time, never delays glass results)
        gsmArenaCardJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            gsmArenaCardRepository.loadModelCard(rawQuery = q) { cardState ->
                _uiState.update { current ->
                    if (current.activeQuery.equals(q, ignoreCase = true)) {
                        current.copy(gsmArenaCardState = cardState)
                    } else {
                        current
                    }
                }
            }
        }

        searchMasterJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            coroutineScope {
                async {
                    runDeviceSpecLookup(
                        query = q,
                        preferredGsmArenaUrl = preferredGsmArenaUrl,
                        bypassCache = bypassCache,
                        fallbackImageUrl = initialImageUrl
                    )
                }
                async {
                    runAiLookup(
                        query = q,
                        preference = pref,
                        bypassCache = bypassCache,
                        preferredGsmArenaUrl = preferredGsmArenaUrl
                    )
                }
                async {
                    runMeiboLookup(
                        query = q,
                        categoryId = currentCategoryId,
                        bypassCache = bypassCache
                    )
                }
                async {
                    runNEMinuteLookup(
                        query = q,
                        bypassCache = bypassCache
                    )
                }
            }
        }
    }

    private suspend fun runDeviceSpecLookup(
        query: String,
        preferredGsmArenaUrl: String?,
        bypassCache: Boolean,
        fallbackImageUrl: String? = null
    ) {
        // Instant 0ms Room upgrade if this device was previously viewed
        if (!bypassCache) {
            gsmArenaRepository.findBestLocalSpec(query)?.let { localSpec ->
                val trustedLocalImg = localSpec.imageUrl.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                val trustedFallbackImg = fallbackImageUrl?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                val enrichedLocal = localSpec.copy(
                    imageUrl = trustedLocalImg ?: trustedFallbackImg.orEmpty()
                )
                _uiState.update { state ->
                    if (state.activeQuery.equals(query, ignoreCase = true)) {
                        state.copy(activeDeviceSpec = enrichedLocal)
                    } else {
                        state
                    }
                }
            }
        }

        var fetched = try {
            if (!preferredGsmArenaUrl.isNullOrBlank()) {
                gsmArenaRepository.getDeviceSpecBySlug(
                    deviceSlug = preferredGsmArenaUrl,
                    title = query,
                    fallbackImageUrl = fallbackImageUrl.orEmpty()
                )
            } else {
                gsmArenaRepository.getDeviceSpec(
                    query = query,
                    preferredDetailUrl = null,
                    forceRefresh = bypassCache
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }

        if ((fetched == null || !fetched.hasValidDimensions()) && preferredGsmArenaUrl.isNullOrBlank()) {
            val aliasCand = SmartQueryEngine.getAliasGroupModels(query, limit = 4)
                .firstOrNull { cand ->
                    !cand.equals(query, ignoreCase = true) &&
                        GsmArenaRepository.extractBrandFromModel(cand).isNotBlank()
                }
            if (!aliasCand.isNullOrBlank()) {
                val aliasFetched = try {
                    gsmArenaRepository.getDeviceSpec(
                        query = aliasCand,
                        preferredDetailUrl = null,
                        forceRefresh = bypassCache
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                if (aliasFetched != null &&
                    (fetched == null || aliasFetched.hasValidDimensions() ||
                        (fetched.imageUrl.isBlank() && aliasFetched.imageUrl.isNotBlank()))
                ) {
                    fetched = aliasFetched
                }
            }
        }

        if (fetched != null) {
            _uiState.update { state ->
                if (!state.activeQuery.equals(query, ignoreCase = true)) return@update state
                val existing = state.activeDeviceSpec
                val existingTrustedImg = existing?.imageUrl?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                val fetchedTrustedImg = fetched.imageUrl.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                val fallbackTrustedImg = fallbackImageUrl?.takeIf { GsmArenaRepository.isTrustedDeviceImageUrl(it) }
                val finalImg = fetchedTrustedImg ?: fallbackTrustedImg ?: existingTrustedImg.orEmpty()
                val enrichedFetched = if (finalImg != fetched.imageUrl) {
                    fetched.copy(imageUrl = finalImg)
                } else {
                    fetched
                }
                state.copy(activeDeviceSpec = enrichedFetched)
            }
            if (_uiState.value.meiboProducts.isNotEmpty() || _uiState.value.neMinuteItems.isNotEmpty()) {
                onCatalogLoadedForQuery(query)
            }
        }
    }

    private fun launchAiLookup(
        query: String,
        preference: AiModelPreference,
        bypassCache: Boolean,
        preferredGsmArenaUrl: String?
    ) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runAiLookup(query, preference, bypassCache, preferredGsmArenaUrl)
        }
    }

    private suspend fun runAiLookup(
        query: String,
        preference: AiModelPreference,
        bypassCache: Boolean,
        preferredGsmArenaUrl: String?
    ) {
        if (!bypassCache && preferredGsmArenaUrl.isNullOrBlank()) {
            aiRepository.getCachedResponse(query, preference)?.let { cached ->
                _uiState.update { state ->
                    state.copy(
                        aiState = AiResponseUiState.Success(cached),
                        activeDeviceSpec = state.activeDeviceSpec ?: cached.heroSpec
                    )
                }
                return
            }
        }

        _uiState.update {
            it.copy(
                aiState = AiResponseUiState.Loading(
                    query = query,
                    stageAiName = "Glass Finder AI",
                    stageSubtitle = "Checking factory molds, live GSMArena specs & consensus..."
                )
            )
        }

        try {
            val response = aiRepository.fetchCompatibilityResponse(
                phoneModel = query,
                preference = preference,
                bypassCache = bypassCache,
                preferredGsmArenaUrl = preferredGsmArenaUrl,
                onStageChanged = { stageAiName, stageSubtitle ->
                    _uiState.update {
                        it.copy(
                            aiState = AiResponseUiState.Loading(
                                query = query,
                                stageAiName = stageAiName,
                                stageSubtitle = stageSubtitle
                            )
                        )
                    }
                }
            )
            val liveState = _uiState.value
            val finalResponse = if (
                liveState.activeQuery.equals(query, ignoreCase = true) &&
                (liveState.meiboProducts.isNotEmpty() || liveState.neMinuteItems.isNotEmpty())
            ) {
                val bestSpec = response.heroSpec?.takeIf {
                    it.hasValidDimensions() || it.imageUrl.isNotBlank()
                } ?: liveState.activeDeviceSpec
                val catalogMerged = aiRepository.synthesizeFromCatalogs(
                    phoneModel = query,
                    preference = preference,
                    meiboProducts = liveState.meiboProducts,
                    neMinuteItems = liveState.neMinuteItems,
                    existingHeroSpec = bestSpec
                )
                if (catalogMerged.matchedModels.size > response.matchedModels.size ||
                    (response.isFuzzyFallback && catalogMerged.matchedModels.isNotEmpty())
                ) {
                    catalogMerged
                } else {
                    response
                }
            } else {
                response
            }

            _uiState.update { state ->
                val resolvedSpec = finalResponse.heroSpec?.takeIf {
                    it.hasValidDimensions() || it.imageUrl.isNotBlank()
                } ?: state.activeDeviceSpec ?: finalResponse.heroSpec
                state.copy(
                    aiState = AiResponseUiState.Success(finalResponse),
                    activeDeviceSpec = resolvedSpec
                )
            }

            // If Top Device Card is still a bare-code placeholder, resolve Brand+Model via AI response
            val currentAfterAi = _uiState.value
            val currentSpecAfterAi = currentAfterAi.activeDeviceSpec
            if (currentAfterAi.activeQuery.equals(query, ignoreCase = true) &&
                (currentSpecAfterAi == null ||
                    !currentSpecAfterAi.hasValidDimensions() ||
                    currentSpecAfterAi.gsmArenaUrl.isBlank() ||
                    currentSpecAfterAi.imageUrl.isBlank())
            ) {
                val queryKey = SmartQueryEngine.normalizeModelKeyForMatch(
                    SmartQueryEngine.stripBrand(query).ifBlank { query }
                )
                val brandCands = buildList {
                    if (GsmArenaRepository.extractBrandFromModel(finalResponse.normalizedQuery).isNotBlank() &&
                        finalResponse.normalizedQuery.contains(' ')
                    ) {
                        add(finalResponse.normalizedQuery)
                    }
                    finalResponse.matchedModels.forEach { m ->
                        if (GsmArenaRepository.extractBrandFromModel(m).isNotBlank() && m.contains(' ')) {
                            add(m)
                        }
                    }
                }
                val bestAiBrandCand = brandCands.firstOrNull { cand ->
                    SmartQueryEngine.normalizeModelKeyForMatch(SmartQueryEngine.stripBrand(cand)) == queryKey
                } ?: brandCands.firstOrNull()

                if (!bestAiBrandCand.isNullOrBlank()) {
                    triggerBackgroundSpecUpgrade(query = query, candidateModel = bestAiBrandCand)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(UNIFIED_VM_TAG, "AI compatibility lookup error for '$query'", e)
            val norm = SmartQueryEngine.normalizeQueryForAi(query)
            val fallbackModels = SmartQueryEngine.findFuzzyLocalModels(query, limit = 8)
            _uiState.update {
                it.copy(
                    aiState = AiResponseUiState.Success(
                        AiCompatibilityResponse(
                            query = query,
                            normalizedQuery = norm.coreQuery.ifBlank { query },
                            respondingAiName = "Local Model Matcher",
                            respondingModelId = "local-fuzzy-matcher",
                            matchedModels = fallbackModels,
                            rawText = fallbackModels.joinToString("\n") { "- $it" },
                            latencyMs = 1L,
                            stageTag = "STAGE 4 • FUZZY MATCH",
                            wasTypoCorrected = norm.wasTypoCorrected,
                            isFuzzyFallback = true,
                            fromCache = false
                        )
                    )
                )
            }
        }
    }

    private fun launchMeiboLookup(
        query: String,
        categoryId: String,
        bypassCache: Boolean
    ) {
        meiboJob?.cancel()
        meiboJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runMeiboLookup(query, categoryId, bypassCache)
        }
    }

    private suspend fun runMeiboLookup(
        query: String,
        categoryId: String,
        bypassCache: Boolean
    ) {
        val q = query.trim()
        if (q.isEmpty() && categoryId.isEmpty()) {
            _uiState.update {
                it.copy(
                    meiboProducts = emptyList(),
                    meiboResolution = null,
                    isMeiboLoading = false,
                    meiboError = null
                )
            }
            return
        }

        val cacheKey = "$categoryId|${SmartQueryEngine.normalizeAlphanumeric(q)}"
        val cached = if (!bypassCache) meiboCache.get(cacheKey) else null

        if (cached != null) {
            _uiState.update {
                it.copy(
                    meiboProducts = cached.items,
                    meiboResolution = cached.toInfo(),
                    isMeiboLoading = false,
                    meiboError = null
                )
            }
            if (q.isNotEmpty() && cached.items.isNotEmpty()) {
                onCatalogLoadedForQuery(q)
            }
        } else {
            _uiState.update {
                it.copy(
                    isMeiboLoading = true,
                    meiboError = null,
                    meiboResolution = if (q.isEmpty()) null else it.meiboResolution
                )
            }
        }

        try {
            val resolution = meiboRepository.searchProductsSmart(
                context = appContext,
                categoryId = categoryId,
                keyword = q,
                bypassCache = bypassCache
            )

            resolution.items.forEach { product ->
                indexedModels.addAll(product.mobiles)
            }

            if (resolution.items.isNotEmpty()) {
                meiboCache.put(cacheKey, resolution)
                meiboRepository.saveProductsSnapshotToDisk(appContext, resolution.items)
            }

            _uiState.update {
                it.copy(
                    meiboProducts = resolution.items,
                    meiboResolution = if (q.isNotEmpty()) resolution.toInfo() else null,
                    isMeiboLoading = false,
                    meiboError = null
                )
            }
            if (q.isNotEmpty() && resolution.items.isNotEmpty()) {
                onCatalogLoadedForQuery(q)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (cached == null) {
                val errText = if (NetworkHelper.isNetworkOrIpIssue(e)) {
                    "NETWORK_IP_ISSUE"
                } else {
                    "Failed to load Meibo: ${e.localizedMessage ?: "Connection error"}"
                }
                _uiState.update {
                    it.copy(
                        isMeiboLoading = false,
                        meiboError = errText
                    )
                }
            } else {
                _uiState.update { it.copy(isMeiboLoading = false) }
            }
        }
    }

    private fun launchNEMinuteLookup(
        query: String,
        bypassCache: Boolean
    ) {
        neMinuteJob?.cancel()
        neMinuteJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runNEMinuteLookup(query, bypassCache)
        }
    }

    private suspend fun runNEMinuteLookup(
        query: String,
        bypassCache: Boolean
    ) {
        val q = query.trim()
        if (q.isEmpty()) {
            _uiState.update {
                it.copy(
                    neMinuteItems = emptyList(),
                    neMinuteResolution = null,
                    isNEMinuteLoading = false,
                    neMinuteError = null
                )
            }
            return
        }

        val cacheKey = SmartQueryEngine.normalizeAlphanumeric(q)
        val cached = if (!bypassCache) neMinuteCache.get(cacheKey) else null

        if (cached != null) {
            _uiState.update {
                it.copy(
                    neMinuteItems = cached.items,
                    neMinuteResolution = cached.toInfo(),
                    isNEMinuteLoading = false,
                    neMinuteError = null
                )
            }
            if (q.isNotEmpty() && cached.items.isNotEmpty()) {
                onCatalogLoadedForQuery(q)
            }
        } else {
            _uiState.update {
                it.copy(
                    isNEMinuteLoading = true,
                    neMinuteError = null
                )
            }
        }

        try {
            val resolution = neMinuteScraper.scrapeWithSmartFallback(
                keyword = q,
                bypassCache = bypassCache
            )

            resolution.items.forEach { item ->
                indexedModels.addAll(item.compatibleDevices)
                item.deviceGroups.forEach { g -> indexedModels.addAll(g.devices) }
            }

            if (resolution.items.isNotEmpty()) {
                neMinuteCache.put(cacheKey, resolution)
            }

            _uiState.update {
                it.copy(
                    neMinuteItems = resolution.items,
                    neMinuteResolution = resolution.toInfo(),
                    isNEMinuteLoading = false,
                    neMinuteError = null
                )
            }
            if (q.isNotEmpty() && resolution.items.isNotEmpty()) {
                onCatalogLoadedForQuery(q)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (cached == null) {
                val errText = if (NetworkHelper.isNetworkOrIpIssue(e)) {
                    "NETWORK_IP_ISSUE"
                } else {
                    "Failed to load NE-Minute: ${e.localizedMessage ?: "Connection error"}"
                }
                _uiState.update {
                    it.copy(
                        isNEMinuteLoading = false,
                        neMinuteError = errText
                    )
                }
            } else {
                _uiState.update { it.copy(isNEMinuteLoading = false) }
            }
        }
    }

    /**
     * Triggered automatically whenever Meibo or NE-Minute finishes loading for the active query:
     * 1. Re-synthesizes Glass Finder AI directly from all loaded factory mold cards so bare queries
     *    like "Y04" immediately show every unique compatible model across matched molds.
     * 2. Uses starred full Brand+Model hits (e.g. "Vivo Y04") to upgrade blank top GSMArena device cards.
     */
    private fun onCatalogLoadedForQuery(query: String) {
        val snapshot = _uiState.value
        if (!snapshot.activeQuery.equals(query, ignoreCase = true)) return
        if (snapshot.meiboProducts.isEmpty() && snapshot.neMinuteItems.isEmpty()) return

        catalogSynthesisJob?.cancel()
        catalogSynthesisJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            val state = _uiState.value
            if (!state.activeQuery.equals(query, ignoreCase = true)) return@launch

            val synthesized = aiRepository.synthesizeFromCatalogs(
                phoneModel = query,
                preference = state.aiModelPreference,
                meiboProducts = state.meiboProducts,
                neMinuteItems = state.neMinuteItems,
                existingHeroSpec = state.activeDeviceSpec
            )

            _uiState.update { current ->
                if (!current.activeQuery.equals(query, ignoreCase = true)) return@update current
                val currentSuccess = (current.aiState as? AiResponseUiState.Success)?.response
                val shouldReplace = when {
                    synthesized.matchedModels.isEmpty() -> false
                    currentSuccess == null -> !synthesized.isFuzzyFallback
                    currentSuccess.isFuzzyFallback -> true
                    synthesized.matchedModels.size > currentSuccess.matchedModels.size -> true
                    !synthesized.isFuzzyFallback &&
                        synthesized.matchedModels.size >= currentSuccess.matchedModels.size &&
                        synthesized.matchedModels != currentSuccess.matchedModels -> true
                    else -> false
                }
                val resolvedSpec = synthesized.heroSpec?.takeIf {
                    it.hasValidDimensions() || it.imageUrl.isNotBlank()
                } ?: current.activeDeviceSpec
                if (shouldReplace) {
                    current.copy(
                        aiState = AiResponseUiState.Success(synthesized),
                        activeDeviceSpec = resolvedSpec
                    )
                } else {
                    current
                }
            }
        }

        // Upgrade Top Device Spec Card if still missing dimensions, screen inches, brand, or product photo
        val currentSpec = snapshot.activeDeviceSpec
        val needsSpecUpgrade = currentSpec == null ||
            !currentSpec.hasValidDimensions() ||
            currentSpec.imageUrl.isBlank() ||
            currentSpec.displayInches <= 4.0 ||
            GsmArenaRepository.extractBrandFromModel(currentSpec.model).isBlank()
        if (needsSpecUpgrade) {
            val cleanQueryKey = SmartQueryEngine.normalizeModelKeyForMatch(
                SmartQueryEngine.stripBrand(query).ifBlank { query }
            )
            val starred = aiRepository.extractStarredCatalogModels(
                query = query,
                meiboProducts = snapshot.meiboProducts,
                neMinuteItems = snapshot.neMinuteItems
            )
            val brandModels = starred.filter { cand ->
                GsmArenaRepository.extractBrandFromModel(cand).isNotBlank() && cand.contains(' ')
            }
            val bestBrandModel = brandModels.firstOrNull { cand ->
                SmartQueryEngine.normalizeModelKeyForMatch(SmartQueryEngine.stripBrand(cand)) == cleanQueryKey
            } ?: brandModels.firstOrNull()

            if (!bestBrandModel.isNullOrBlank()) {
                triggerBackgroundSpecUpgrade(query = query, candidateModel = bestBrandModel)
            }
        }
    }

    private fun triggerBackgroundSpecUpgrade(query: String, candidateModel: String) {
        val candKey = SmartQueryEngine.normalizeModelKeyForMatch(candidateModel)
        if (candKey.isEmpty() || candKey == lastUpgradeCandidateKey) return
        lastUpgradeCandidateKey = candKey
        specUpgradeJob?.cancel()
        specUpgradeJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            val upgradedSpec = try {
                gsmArenaRepository.getDeviceSpec(query = candidateModel)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            } ?: return@launch

            _uiState.update { current ->
                if (!current.activeQuery.equals(query, ignoreCase = true)) return@update current
                val existingSpec = current.activeDeviceSpec
                val mergedImage = listOf(
                    upgradedSpec.imageUrl,
                    existingSpec?.imageUrl.orEmpty()
                ).firstOrNull { GsmArenaRepository.isTrustedDeviceImageUrl(it) }.orEmpty()
                val mergedHeight = if (upgradedSpec.hasValidDimensions()) {
                    upgradedSpec.heightMm
                } else {
                    existingSpec?.heightMm ?: 0.0
                }
                val mergedWidth = if (upgradedSpec.hasValidDimensions()) {
                    upgradedSpec.widthMm
                } else {
                    existingSpec?.widthMm ?: 0.0
                }
                val mergedInches = if (upgradedSpec.displayInches > 4.0) {
                    upgradedSpec.displayInches
                } else {
                    existingSpec?.displayInches ?: 0.0
                }
                val mergedVerifiedCurved = upgradedSpec.verifiedIsCurved ?: existingSpec?.verifiedIsCurved
                val mergedVerifiedCutout = upgradedSpec.verifiedCutoutType?.takeIf { it.isNotBlank() }
                    ?: existingSpec?.verifiedCutoutType?.takeIf { it.isNotBlank() }
                val mergedPanel = upgradedSpec.displayPanel?.takeIf { it.isNotBlank() }
                    ?: existingSpec?.displayPanel?.takeIf { it.isNotBlank() }
                val finalSpec = upgradedSpec.copy(
                    heightMm = mergedHeight,
                    widthMm = mergedWidth,
                    displayInches = mergedInches,
                    isCurved = mergedVerifiedCurved == true,
                    cutoutType = mergedVerifiedCutout.orEmpty(),
                    imageUrl = mergedImage,
                    verifiedInches = upgradedSpec.verifiedInches ?: existingSpec?.verifiedInches
                        ?: mergedInches.takeIf { it > 4.0 }?.toFloat(),
                    verifiedIsCurved = mergedVerifiedCurved,
                    displayPanel = mergedPanel,
                    verifiedCutoutType = mergedVerifiedCutout,
                    verifiedHeightMm = upgradedSpec.verifiedHeightMm ?: existingSpec?.verifiedHeightMm
                        ?: mergedHeight.takeIf { it > 0.0 }?.toFloat(),
                    verifiedWidthMm = upgradedSpec.verifiedWidthMm ?: existingSpec?.verifiedWidthMm
                        ?: mergedWidth.takeIf { it > 0.0 }?.toFloat()
                )
                current.copy(activeDeviceSpec = finalSpec)
            }

            // Re-attach upgraded spec (dimensions, photo, screen profile) to synthesized AI response
            val latest = _uiState.value
            val attachedSpec = latest.activeDeviceSpec
            if (attachedSpec != null &&
                latest.activeQuery.equals(query, ignoreCase = true) &&
                (latest.meiboProducts.isNotEmpty() || latest.neMinuteItems.isNotEmpty())
            ) {
                val resynth = aiRepository.synthesizeFromCatalogs(
                    phoneModel = query,
                    preference = latest.aiModelPreference,
                    meiboProducts = latest.meiboProducts,
                    neMinuteItems = latest.neMinuteItems,
                    existingHeroSpec = attachedSpec
                )
                _uiState.update { current ->
                    if (!current.activeQuery.equals(query, ignoreCase = true)) return@update current
                    val existing = (current.aiState as? AiResponseUiState.Success)?.response
                    if (existing == null ||
                        existing.isFuzzyFallback ||
                        resynth.matchedModels.size >= existing.matchedModels.size
                    ) {
                        current.copy(
                            aiState = AiResponseUiState.Success(resynth),
                            activeDeviceSpec = attachedSpec
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    /**
     * Filters the Meibo Catalog tab by category without disturbing AI Response or NE-Minute.
     */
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
        if (q.isNotEmpty() || nextId.isNotEmpty()) {
            launchMeiboLookup(query = q, categoryId = nextId, bypassCache = false)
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
        launchAiLookup(
            query = q,
            preference = state.aiModelPreference,
            bypassCache = true,
            preferredGsmArenaUrl = state.activeDeviceSpec?.gsmArenaUrl?.ifBlank { null }
        )
    }

    fun retryMeibo() {
        val state = _uiState.value
        launchMeiboLookup(
            query = state.activeQuery,
            categoryId = state.selectedMeiboCategoryId,
            bypassCache = true
        )
    }

    fun retryNEMinute() {
        val q = _uiState.value.activeQuery.trim()
        if (q.isNotEmpty()) {
            launchNEMinuteLookup(query = q, bypassCache = true)
        }
    }

    fun refreshAll() {
        meiboCache.evictAll()
        neMinuteCache.evictAll()
        meiboRepository.clearProductCache()
        neMinuteScraper.clearCache()
        aiRepository.clearCache()
        SmartQueryEngine.clearResolvedCache()

        val state = _uiState.value
        val q = state.activeQuery.trim()
        if (q.isNotEmpty()) {
            searchAll(query = q, bypassCache = true, saveHistory = false)
        } else if (state.selectedMeiboCategoryId.isNotEmpty()) {
            launchMeiboLookup(query = "", categoryId = state.selectedMeiboCategoryId, bypassCache = true)
        } else {
            hydrateCacheThenRefreshInBackground()
        }
    }

    fun resetAll() {
        searchMasterJob?.cancel()
        specJob?.cancel()
        aiJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        catalogSynthesisJob?.cancel()
        specUpgradeJob?.cancel()
        gsmArenaCardJob?.cancel()
        autocompleteJob?.cancel()
        lastUpgradeCandidateKey = ""
        val current = _uiState.value
        _uiState.value = UnifiedSearchUiState(
            meiboCategories = current.meiboCategories,
            aiModelPreference = current.aiModelPreference,
            autocompleteDeviceFilter = current.autocompleteDeviceFilter
        )
    }
}
