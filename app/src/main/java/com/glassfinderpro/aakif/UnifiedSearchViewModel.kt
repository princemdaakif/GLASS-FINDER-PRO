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
    // Live GSMArena Autocomplete (up to 25 dynamic Phone & Tablet items)
    val autocompleteSuggestions: List<AutocompletePhoneItem> = emptyList(),
    val autocompleteDeviceFilter: DeviceTypeFilter = DeviceTypeFilter.ALL,
    val isLiveAutocompleteLoading: Boolean = false,
    val showAutocompleteDropdown: Boolean = false,
    // Top Section: Dual AI Response (`Server Merge` | `Gemini Real-Time`) & Device Spec
    val aiTabMode: AiTabMode = AiTabMode.SERVER_MERGE,
    val aiState: AiResponseUiState = AiResponseUiState.Idle,
    val geminiState: AiResponseUiState = AiResponseUiState.Idle,
    val savedGeminiKey: String = "",
    val hasGeminiKey: Boolean = false,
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
        get() = (aiTabMode == AiTabMode.SERVER_MERGE && aiState is AiResponseUiState.Loading) ||
            (aiTabMode == AiTabMode.GEMINI_REALTIME && geminiState is AiResponseUiState.Loading) ||
            isMeiboLoading ||
            isNEMinuteLoading

    val showResultsLayout: Boolean
        get() = hasSearched || selectedMeiboCategoryId.isNotEmpty()
}

/**
 * Single unified ViewModel orchestrating concurrent searches across:
 *   1. Top Section: Live GSMArena Device Spec + Glass Finder AI Response
 *   2. Bottom 2-Tab Switcher:
 *      - Tab 1: Meibo Catalog API (WeilitelRepository)
 *      - Tab 2: NE-Minute Catalog API (NEMinuteScraper)
 *
 * Also drives 100% live GSMArena Phone + Tablet autocomplete (120ms debounce, up to 25 items),
 * persists the 25 most recent searches in Room (`SearchDao`), and maintains the in-memory model
 * index for Rambler Voice Search.
 */
class UnifiedSearchViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val aiRepository by lazy { AiResponseRepository(appContext) }
    private val meiboRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }
    private val gsmArenaRepository by lazy { GsmArenaRepository.getInstance(appContext) }
    private val searchDao by lazy { AppDatabase.getDatabase(appContext).searchDao() }
    private val themePreferences by lazy { ThemePreferences(appContext) }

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
    private var geminiJob: Job? = null
    private var meiboJob: Job? = null
    private var neMinuteJob: Job? = null
    private var catalogSynthesisJob: Job? = null
    private var specUpgradeJob: Job? = null
    private var autocompleteJob: Job? = null

    @Volatile
    private var lastUpgradeCandidateKey: String = ""

    @Volatile
    private var hasUserToggledAiTab: Boolean = false

    init {
        observeGeminiKeyPreference()
        hydrateCacheThenRefreshInBackground()
    }

    private fun observeGeminiKeyPreference() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            themePreferences.geminiApiKey.collect { rawKey ->
                val cleanKey = rawKey.trim()
                val configured = cleanKey.isNotBlank()
                _uiState.update { state ->
                    state.copy(
                        savedGeminiKey = cleanKey,
                        hasGeminiKey = configured
                    )
                }
            }
        }
    }

    private fun hydrateCacheThenRefreshInBackground() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            coroutineScope {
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

    fun applyDefaultAiTabMode(mode: AiTabMode) {
        if (!hasUserToggledAiTab && !_uiState.value.hasSearched && _uiState.value.aiTabMode != mode) {
            _uiState.update { it.copy(aiTabMode = mode) }
        }
    }

    fun selectAiTabMode(mode: AiTabMode) {
        hasUserToggledAiTab = true
        val prevState = _uiState.value
        if (prevState.aiTabMode != mode) {
            _uiState.update { it.copy(aiTabMode = mode) }
        }
        val activeQuery = prevState.activeQuery.trim()
        if (mode == AiTabMode.GEMINI_REALTIME && prevState.hasSearched && activeQuery.isNotEmpty()) {
            val key = prevState.savedGeminiKey.trim()
            if (key.isNotBlank()) {
                val existingSuccess = (prevState.geminiState as? AiResponseUiState.Success)?.response
                val needsFetch = existingSuccess == null ||
                    !existingSuccess.query.equals(activeQuery, ignoreCase = true)
                if (needsFetch && prevState.geminiState !is AiResponseUiState.Loading) {
                    launchGeminiLookup(query = activeQuery, apiKey = key, bypassCache = false)
                }
            }
        }
    }

    suspend fun verifyAndSaveGeminiKey(apiKey: String): GeminiKeyVerifyResult {
        val trimmed = apiKey.trim()
        val result = aiRepository.verifyGeminiApiKey(trimmed)
        if (result.isSuccess) {
            themePreferences.setGeminiApiKey(trimmed)
            aiRepository.clearGeminiCache()
            val snapshot = _uiState.value
            _uiState.update {
                it.copy(
                    savedGeminiKey = trimmed,
                    hasGeminiKey = true,
                    geminiState = AiResponseUiState.Idle
                )
            }
            val activeQuery = snapshot.activeQuery.trim()
            if (snapshot.hasSearched &&
                activeQuery.isNotEmpty() &&
                _uiState.value.aiTabMode == AiTabMode.GEMINI_REALTIME
            ) {
                launchGeminiLookup(query = activeQuery, apiKey = trimmed, bypassCache = true)
            }
        }
        return result
    }

    fun removeGeminiKey() {
        geminiJob?.cancel()
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            themePreferences.setGeminiApiKey("")
            aiRepository.clearGeminiCache()
        }
        _uiState.update {
            it.copy(
                savedGeminiKey = "",
                hasGeminiKey = false,
                geminiState = AiResponseUiState.Idle
            )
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
     * 3. After a crisp 120ms debounce, fetches up to 25 live Phone & Tablet devices dynamically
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

            // Crisp 120ms debounce before querying live GSMArena
            delay(120L)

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

        val immediateSpec = item.cachedSpec ?: DeviceSpecEntity(
            modelKey = item.modelKey.ifBlank { SmartQueryEngine.normalizeModelKeyForMatch(model) },
            model = model,
            brand = item.brand.ifBlank { GsmArenaRepository.extractBrandFromModel(model) },
            deviceType = item.deviceType,
            heightMm = item.heightMm,
            widthMm = item.widthMm,
            displayInches = item.displayInches,
            imageUrl = item.imageUrl.ifBlank { GsmArenaRepository.buildFallbackPhotoUrl(model) },
            gsmArenaUrl = item.gsmArenaUrl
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
        val snapshotBefore = _uiState.value
        val pref = preferenceOverride ?: snapshotBefore.aiModelPreference
        val currentCategoryId = snapshotBefore.selectedMeiboCategoryId
        val activeAiTab = snapshotBefore.aiTabMode
        val geminiKey = snapshotBefore.savedGeminiKey.trim()
        _uiState.update {
            it.copy(
                activeQuery = q,
                hasSearched = true,
                activeDeviceSpec = immediateTopSpec,
                aiModelPreference = pref,
                geminiState = if (activeAiTab == AiTabMode.GEMINI_REALTIME && geminiKey.isNotBlank()) {
                    AiResponseUiState.Loading(
                        query = q,
                        stageAiName = AiResponseRepository.AI_NAME_GEMINI_REALTIME,
                        stageSubtitle = "Searching live web specs with Gemini 2.5 Flash..."
                    )
                } else {
                    AiResponseUiState.Idle
                }
            )
        }

        searchMasterJob?.cancel()
        specJob?.cancel()
        aiJob?.cancel()
        geminiJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        catalogSynthesisJob?.cancel()
        specUpgradeJob?.cancel()
        lastUpgradeCandidateKey = ""

        searchMasterJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            coroutineScope {
                async {
                    runDeviceSpecLookup(
                        query = q,
                        preferredGsmArenaUrl = preferredGsmArenaUrl,
                        bypassCache = bypassCache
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
                if (activeAiTab == AiTabMode.GEMINI_REALTIME && geminiKey.isNotBlank()) {
                    async {
                        runGeminiLookup(
                            query = q,
                            apiKey = geminiKey,
                            bypassCache = bypassCache
                        )
                    }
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
        bypassCache: Boolean
    ) {
        // Instant 0ms Room upgrade if this device was previously viewed
        if (!bypassCache) {
            gsmArenaRepository.findBestLocalSpec(query)?.let { localSpec ->
                val enrichedLocal = if (localSpec.imageUrl.isBlank()) {
                    localSpec.copy(imageUrl = GsmArenaRepository.buildFallbackPhotoUrl(localSpec.model))
                } else {
                    localSpec
                }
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
            gsmArenaRepository.getDeviceSpec(
                query = query,
                preferredDetailUrl = preferredGsmArenaUrl,
                forceRefresh = bypassCache
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }

        if (fetched == null && preferredGsmArenaUrl.isNullOrBlank()) {
            val aliasCand = SmartQueryEngine.getAliasGroupModels(query, limit = 4)
                .firstOrNull { cand ->
                    !cand.equals(query, ignoreCase = true) &&
                        GsmArenaRepository.extractBrandFromModel(cand).isNotBlank()
                }
            if (!aliasCand.isNullOrBlank()) {
                fetched = try {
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
            }
        }

        if (fetched != null) {
            val enrichedFetched = if (fetched.imageUrl.isBlank()) {
                fetched.copy(imageUrl = GsmArenaRepository.buildFallbackPhotoUrl(fetched.model))
            } else {
                fetched
            }
            _uiState.update { state ->
                if (state.activeQuery.equals(query, ignoreCase = true)) {
                    state.copy(activeDeviceSpec = enrichedFetched)
                } else {
                    state
                }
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

    private fun launchGeminiLookup(
        query: String,
        apiKey: String,
        bypassCache: Boolean
    ) {
        geminiJob?.cancel()
        geminiJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runGeminiLookup(query = query, apiKey = apiKey, bypassCache = bypassCache)
        }
    }

    private suspend fun runGeminiLookup(
        query: String,
        apiKey: String,
        bypassCache: Boolean
    ) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            _uiState.update { it.copy(geminiState = AiResponseUiState.Idle) }
            return
        }
        _uiState.update {
            it.copy(
                geminiState = AiResponseUiState.Loading(
                    query = query,
                    stageAiName = AiResponseRepository.AI_NAME_GEMINI_REALTIME,
                    stageSubtitle = "Searching live web specs with Gemini 2.5 Flash..."
                )
            )
        }
        try {
            val existingHero = _uiState.value.activeDeviceSpec?.takeIf {
                it.hasValidDimensions() || it.imageUrl.isNotBlank()
            }
            val response = aiRepository.fetchGeminiRealTimeResponse(
                phoneModel = query,
                apiKey = cleanKey,
                bypassCache = bypassCache,
                existingHeroSpec = existingHero
            )
            _uiState.update { state ->
                if (!state.activeQuery.equals(query, ignoreCase = true)) return@update state
                val resolvedSpec = response.heroSpec?.takeIf {
                    it.hasValidDimensions() || it.imageUrl.isNotBlank()
                } ?: state.activeDeviceSpec ?: response.heroSpec
                state.copy(
                    geminiState = AiResponseUiState.Success(response),
                    activeDeviceSpec = resolvedSpec
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(UNIFIED_VM_TAG, "Gemini Real-Time lookup error for '$query'", e)
            _uiState.update { state ->
                if (!state.activeQuery.equals(query, ignoreCase = true)) return@update state
                state.copy(
                    geminiState = AiResponseUiState.Error(
                        query = query,
                        message = e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Could not reach Gemini 2.5 Flash. Check your API key or network."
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

        // Upgrade Top GSMArena Device Spec Card if still missing dimensions or real GSMArena photo
        val currentSpec = snapshot.activeDeviceSpec
        val needsSpecUpgrade = currentSpec == null ||
            !currentSpec.hasValidDimensions() ||
            currentSpec.gsmArenaUrl.isBlank() ||
            currentSpec.imageUrl.isBlank()
        if (needsSpecUpgrade) {
            val starred = aiRepository.extractStarredCatalogModels(
                query = query,
                meiboProducts = snapshot.meiboProducts,
                neMinuteItems = snapshot.neMinuteItems
            )
            val bestBrandModel = starred.firstOrNull { cand ->
                GsmArenaRepository.extractBrandFromModel(cand).isNotBlank() && cand.contains(' ')
            }
            if (!bestBrandModel.isNullOrBlank()) {
                val candKey = SmartQueryEngine.normalizeModelKeyForMatch(bestBrandModel)
                if (candKey.isNotEmpty() && candKey != lastUpgradeCandidateKey) {
                    lastUpgradeCandidateKey = candKey
                    specUpgradeJob?.cancel()
                    specUpgradeJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
                        val upgradedSpec = try {
                            gsmArenaRepository.getDeviceSpec(query = bestBrandModel)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            null
                        } ?: return@launch

                        val finalSpec = if (upgradedSpec.imageUrl.isBlank()) {
                            upgradedSpec.copy(imageUrl = GsmArenaRepository.buildFallbackPhotoUrl(upgradedSpec.model))
                        } else {
                            upgradedSpec
                        }
                        _uiState.update { current ->
                            if (current.activeQuery.equals(query, ignoreCase = true)) {
                                current.copy(activeDeviceSpec = finalSpec)
                            } else {
                                current
                            }
                        }

                        // Re-attach upgraded spec (dimensions, photo, screen profile) to synthesized AI response
                        val latest = _uiState.value
                        if (latest.activeQuery.equals(query, ignoreCase = true) &&
                            (latest.meiboProducts.isNotEmpty() || latest.neMinuteItems.isNotEmpty())
                        ) {
                            val resynth = aiRepository.synthesizeFromCatalogs(
                                phoneModel = query,
                                preference = latest.aiModelPreference,
                                meiboProducts = latest.meiboProducts,
                                neMinuteItems = latest.neMinuteItems,
                                existingHeroSpec = finalSpec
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
                                        activeDeviceSpec = finalSpec
                                    )
                                } else {
                                    current
                                }
                            }
                        }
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
        if (state.aiTabMode == AiTabMode.GEMINI_REALTIME) {
            val key = state.savedGeminiKey.trim()
            if (key.isNotBlank()) {
                launchGeminiLookup(query = q, apiKey = key, bypassCache = true)
            }
        } else {
            launchAiLookup(
                query = q,
                preference = state.aiModelPreference,
                bypassCache = true,
                preferredGsmArenaUrl = state.activeDeviceSpec?.gsmArenaUrl?.ifBlank { null }
            )
        }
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
        geminiJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        catalogSynthesisJob?.cancel()
        specUpgradeJob?.cancel()
        autocompleteJob?.cancel()
        lastUpgradeCandidateKey = ""
        val current = _uiState.value
        _uiState.value = UnifiedSearchUiState(
            meiboCategories = current.meiboCategories,
            aiModelPreference = current.aiModelPreference,
            autocompleteDeviceFilter = current.autocompleteDeviceFilter,
            aiTabMode = current.aiTabMode,
            savedGeminiKey = current.savedGeminiKey,
            hasGeminiKey = current.hasGeminiKey
        )
    }
}
