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
    // Top Section: AI Response & Device Spec
    val aiState: AiResponseUiState = AiResponseUiState.Idle,
    val aiTabMode: AiTabMode = AiTabMode.SERVER_MERGE,
    val aiModelPreference: AiModelPreference = AiModelPreference.AUTO,
    val geminiApiKey: String = "",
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
    val hasGeminiApiKey: Boolean
        get() = geminiApiKey.isNotBlank()

    val isAnyLoading: Boolean
        get() = aiState is AiResponseUiState.Loading || isMeiboLoading || isNEMinuteLoading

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
    private var meiboJob: Job? = null
    private var neMinuteJob: Job? = null
    private var catalogSynthesisJob: Job? = null
    private var autocompleteJob: Job? = null
    @Volatile
    private var searchStartedAtMs: Long = 0L

    init {
        observeAiPreferences()
        hydrateCacheThenRefreshInBackground()
    }

    private fun observeAiPreferences() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            val defaultMode = try {
                themePreferences.getDefaultAiTabMode()
            } catch (_: Throwable) {
                AiTabMode.SERVER_MERGE
            }
            _uiState.update { state ->
                if (!state.hasSearched) state.copy(aiTabMode = defaultMode) else state
            }
            themePreferences.geminiApiKey.collect { key ->
                val cleanKey = key.trim()
                _uiState.update { state ->
                    if (state.geminiApiKey == cleanKey) state else state.copy(geminiApiKey = cleanKey)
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
        if (!_uiState.value.hasSearched && _uiState.value.aiTabMode != mode) {
            _uiState.update { it.copy(aiTabMode = mode) }
        }
    }

    fun selectAiTabMode(mode: AiTabMode) {
        val state = _uiState.value
        if (state.aiTabMode == mode) return
        _uiState.update { it.copy(aiTabMode = mode) }

        val q = state.activeQuery.trim()
        if (q.isEmpty()) return

        aiJob?.cancel()
        val cached = aiRepository.getCachedResponse(q, state.aiModelPreference, mode)
        if (cached != null) {
            _uiState.update { curr ->
                curr.copy(
                    aiState = AiResponseUiState.Success(cached),
                    activeDeviceSpec = curr.activeDeviceSpec ?: cached.heroSpec
                )
            }
            if (mode == AiTabMode.SERVER_MERGE &&
                (state.meiboProducts.isNotEmpty() || state.neMinuteItems.isNotEmpty())
            ) {
                triggerServerMergeCatalogSynthesis(q)
            }
            return
        }

        launchAiLookup(
            query = q,
            preference = state.aiModelPreference,
            tabMode = mode,
            bypassCache = false,
            preferredGsmArenaUrl = state.activeDeviceSpec?.gsmArenaUrl?.ifBlank { null }
        )
    }

    suspend fun verifyAndSaveGeminiKey(apiKey: String): GeminiKeyVerifyResult {
        val result = aiRepository.verifyGeminiApiKey(apiKey)
        if (result.isSuccess) {
            val trimmed = apiKey.trim()
            themePreferences.setGeminiApiKey(trimmed)
            aiRepository.clearGeminiCache()
            _uiState.update { it.copy(geminiApiKey = trimmed) }
            val curr = _uiState.value
            val q = curr.activeQuery.trim()
            if (q.isNotEmpty() && curr.aiTabMode == AiTabMode.GEMINI_REALTIME) {
                launchAiLookup(
                    query = q,
                    preference = curr.aiModelPreference,
                    tabMode = AiTabMode.GEMINI_REALTIME,
                    bypassCache = true,
                    preferredGsmArenaUrl = curr.activeDeviceSpec?.gsmArenaUrl?.ifBlank { null }
                )
            }
        }
        return result
    }

    fun removeGeminiKey() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            themePreferences.setGeminiApiKey("")
            aiRepository.clearGeminiCache()
            _uiState.update { it.copy(geminiApiKey = "") }
            val curr = _uiState.value
            val q = curr.activeQuery.trim()
            if (q.isNotEmpty() && curr.aiTabMode == AiTabMode.GEMINI_REALTIME) {
                launchAiLookup(
                    query = q,
                    preference = curr.aiModelPreference,
                    tabMode = AiTabMode.GEMINI_REALTIME,
                    bypassCache = true,
                    preferredGsmArenaUrl = curr.activeDeviceSpec?.gsmArenaUrl?.ifBlank { null }
                )
            }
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
                    showAutocompleteDropdown = true
                )
            }

            if (!isOnline) {
                _uiState.update {
                    it.copy(
                        autocompleteSuggestions = cachedHits,
                        isLiveAutocompleteLoading = false,
                        showAutocompleteDropdown = true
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
                    showAutocompleteDropdown = true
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
        val pref = preferenceOverride ?: _uiState.value.aiModelPreference
        val currentCategoryId = _uiState.value.selectedMeiboCategoryId
        _uiState.update {
            it.copy(
                activeQuery = q,
                hasSearched = true,
                activeDeviceSpec = immediateTopSpec,
                aiModelPreference = pref
            )
        }

        searchStartedAtMs = System.currentTimeMillis()
        searchMasterJob?.cancel()
        specJob?.cancel()
        aiJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        catalogSynthesisJob?.cancel()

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
                        tabMode = _uiState.value.aiTabMode,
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

        val fetched = try {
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
            triggerServerMergeCatalogSynthesis(query)
        }
    }

    private fun triggerServerMergeCatalogSynthesis(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val snapshot = _uiState.value
        if (snapshot.aiTabMode != AiTabMode.SERVER_MERGE) return
        if (!snapshot.activeQuery.equals(q, ignoreCase = true)) return
        if (snapshot.meiboProducts.isEmpty() && snapshot.neMinuteItems.isEmpty()) return

        catalogSynthesisJob?.cancel()
        catalogSynthesisJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            val latest = _uiState.value
            if (latest.aiTabMode != AiTabMode.SERVER_MERGE ||
                !latest.activeQuery.equals(q, ignoreCase = true) ||
                (latest.meiboProducts.isEmpty() && latest.neMinuteItems.isEmpty())
            ) {
                return@launch
            }
            val existingResp = (latest.aiState as? AiResponseUiState.Success)?.response
            val elapsed = if (searchStartedAtMs > 0L) {
                (System.currentTimeMillis() - searchStartedAtMs).coerceAtLeast(1L)
            } else {
                0L
            }
            val synthesized = aiRepository.synthesizeFromCatalogs(
                phoneModel = q,
                meiboResults = latest.meiboProducts,
                neMinuteResults = latest.neMinuteItems,
                preference = latest.aiModelPreference,
                knownHeroSpec = latest.activeDeviceSpec,
                existingResponse = existingResp,
                elapsedMs = elapsed
            ) ?: return@launch

            _uiState.update { curr ->
                if (curr.aiTabMode != AiTabMode.SERVER_MERGE ||
                    !curr.activeQuery.equals(q, ignoreCase = true)
                ) {
                    return@update curr
                }
                val resolvedSpec = synthesized.heroSpec?.takeIf {
                    it.hasValidDimensions() || it.imageUrl.isNotBlank()
                } ?: curr.activeDeviceSpec ?: synthesized.heroSpec
                curr.copy(
                    aiState = AiResponseUiState.Success(synthesized),
                    activeDeviceSpec = resolvedSpec
                )
            }
        }
    }

    private fun launchAiLookup(
        query: String,
        preference: AiModelPreference,
        tabMode: AiTabMode,
        bypassCache: Boolean,
        preferredGsmArenaUrl: String?
    ) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            runAiLookup(query, preference, tabMode, bypassCache, preferredGsmArenaUrl)
        }
    }

    private suspend fun runAiLookup(
        query: String,
        preference: AiModelPreference,
        tabMode: AiTabMode,
        bypassCache: Boolean,
        preferredGsmArenaUrl: String?
    ) {
        if (!bypassCache && preferredGsmArenaUrl.isNullOrBlank()) {
            aiRepository.getCachedResponse(query, preference, tabMode)?.let { cached ->
                _uiState.update { state ->
                    if (state.aiTabMode == tabMode && state.activeQuery.equals(query, ignoreCase = true)) {
                        state.copy(
                            aiState = AiResponseUiState.Success(cached),
                            activeDeviceSpec = state.activeDeviceSpec ?: cached.heroSpec
                        )
                    } else {
                        state
                    }
                }
                if (tabMode == AiTabMode.SERVER_MERGE &&
                    (_uiState.value.meiboProducts.isNotEmpty() || _uiState.value.neMinuteItems.isNotEmpty())
                ) {
                    triggerServerMergeCatalogSynthesis(query)
                }
                return
            }
        }

        val initialAiName = if (tabMode == AiTabMode.GEMINI_REALTIME) {
            AiResponseRepository.AI_NAME_GEMINI_FLASH
        } else {
            AiResponseRepository.AI_NAME_SERVER_MERGE
        }
        val initialSubtitle = if (tabMode == AiTabMode.GEMINI_REALTIME) {
            "Searching real-time specs via Gemini 2.5 Flash & Google Search for \"$query\"..."
        } else {
            "Checking factory molds, live GSMArena specs & consensus..."
        }

        _uiState.update { state ->
            if (state.aiTabMode != tabMode) return@update state
            if (state.aiState is AiResponseUiState.Success &&
                !(state.aiState as AiResponseUiState.Success).response.isExactFitOnly
            ) {
                return@update state
            }
            state.copy(
                aiState = AiResponseUiState.Loading(
                    query = query,
                    stageAiName = initialAiName,
                    stageSubtitle = initialSubtitle
                )
            )
        }

        try {
            val response = aiRepository.fetchCompatibilityResponse(
                phoneModel = query,
                preference = preference,
                tabMode = tabMode,
                bypassCache = bypassCache,
                preferredGsmArenaUrl = preferredGsmArenaUrl,
                knownHeroSpec = _uiState.value.activeDeviceSpec,
                onStageChanged = { stageAiName, stageSubtitle ->
                    _uiState.update { state ->
                        if (state.aiTabMode == tabMode &&
                            state.activeQuery.equals(query, ignoreCase = true) &&
                            state.aiState is AiResponseUiState.Loading
                        ) {
                            state.copy(
                                aiState = AiResponseUiState.Loading(
                                    query = query,
                                    stageAiName = stageAiName,
                                    stageSubtitle = stageSubtitle
                                )
                            )
                        } else {
                            state
                        }
                    }
                }
            )

            val snapNow = _uiState.value
            val finalResponse = if (tabMode == AiTabMode.SERVER_MERGE &&
                snapNow.activeQuery.equals(query, ignoreCase = true) &&
                (snapNow.meiboProducts.isNotEmpty() || snapNow.neMinuteItems.isNotEmpty())
            ) {
                aiRepository.synthesizeFromCatalogs(
                    phoneModel = query,
                    meiboResults = snapNow.meiboProducts,
                    neMinuteResults = snapNow.neMinuteItems,
                    preference = preference,
                    knownHeroSpec = response.heroSpec ?: snapNow.activeDeviceSpec,
                    existingResponse = response,
                    elapsedMs = response.latencyMs
                ) ?: response
            } else {
                response
            }

            _uiState.update { state ->
                if (state.aiTabMode != tabMode || !state.activeQuery.equals(query, ignoreCase = true)) {
                    return@update state
                }
                val existingSuccess = (state.aiState as? AiResponseUiState.Success)?.response
                if (existingSuccess != null && !existingSuccess.isExactFitOnly && finalResponse.isExactFitOnly) {
                    return@update state
                }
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
            val cleanModel = norm.coreQuery.ifBlank { query }
            val currentSpec = _uiState.value.activeDeviceSpec
            _uiState.update { state ->
                if (state.aiTabMode != tabMode) return@update state
                state.copy(
                    aiState = AiResponseUiState.Success(
                        AiCompatibilityResponse(
                            query = query,
                            normalizedQuery = cleanModel,
                            respondingAiName = if (tabMode == AiTabMode.GEMINI_REALTIME) {
                                AiResponseRepository.AI_NAME_GEMINI_FLASH
                            } else {
                                AiResponseRepository.AI_NAME_SERVER_MERGE
                            },
                            respondingModelId = "exact-fit-lock",
                            matchedModels = emptyList(),
                            rawText = "",
                            latencyMs = 1L,
                            stageTag = AiResponseRepository.STAGE_EXACT_FIT_ONLY,
                            wasTypoCorrected = norm.wasTypoCorrected,
                            isFuzzyFallback = false,
                            fromCache = false,
                            heroSpec = currentSpec,
                            masterModelName = cleanModel,
                            isExactFitOnly = true,
                            exactFitHint = AiResponseRepository.buildExactFitOnlyHint(cleanModel, currentSpec),
                            aiTabMode = tabMode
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
                triggerServerMergeCatalogSynthesis(q)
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
                triggerServerMergeCatalogSynthesis(q)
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
            if (cached.items.isNotEmpty()) {
                triggerServerMergeCatalogSynthesis(q)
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
            if (resolution.items.isNotEmpty()) {
                triggerServerMergeCatalogSynthesis(q)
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
        if (q.isNotEmpty()) {
            launchAiLookup(
                query = q,
                preference = state.aiModelPreference,
                tabMode = state.aiTabMode,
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
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        catalogSynthesisJob?.cancel()
        autocompleteJob?.cancel()
        val preservedCategories = _uiState.value.meiboCategories
        val preservedPref = _uiState.value.aiModelPreference
        val preservedMode = _uiState.value.aiTabMode
        val preservedGeminiKey = _uiState.value.geminiApiKey
        val preservedFilter = _uiState.value.autocompleteDeviceFilter
        _uiState.value = UnifiedSearchUiState(
            meiboCategories = preservedCategories,
            aiModelPreference = preservedPref,
            aiTabMode = preservedMode,
            geminiApiKey = preservedGeminiKey,
            autocompleteDeviceFilter = preservedFilter
        )
    }
}
