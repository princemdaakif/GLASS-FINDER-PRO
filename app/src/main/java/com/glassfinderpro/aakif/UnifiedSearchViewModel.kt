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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    // Autocomplete (0ms offline + continuous live GSMArena merge, up to 25 Phone & Tablet items)
    val autocompleteSuggestions: List<AutocompletePhoneItem> = emptyList(),
    val autocompleteDeviceFilter: DeviceTypeFilter = DeviceTypeFilter.ALL,
    val isLiveAutocompleteLoading: Boolean = false,
    val showAutocompleteDropdown: Boolean = false,
    // Top Section: AI Response & Device Spec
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
        get() = aiState is AiResponseUiState.Loading || isMeiboLoading || isNEMinuteLoading

    val showResultsLayout: Boolean
        get() = hasSearched || selectedMeiboCategoryId.isNotEmpty()
}

/**
 * Single unified ViewModel orchestrating concurrent searches across:
 *   1. Top Section: AI Response & GSMArena Phone/Tablet Spec (AiResponseRepository + GsmArenaRepository)
 *   2. Bottom 2-Tab Switcher:
 *      - Tab 1: Meibo Catalog API (WeilitelRepository)
 *      - Tab 2: NE-Minute Catalog API (NEMinuteScraper)
 *
 * Also drives the continuous 25-item Phone + Tablet autocomplete dropdown (0ms local + 100ms live merge)
 * and maintains the in-memory model index for Rambler Voice Search.
 */
class UnifiedSearchViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val aiRepository by lazy { AiResponseRepository(appContext) }
    private val meiboRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }
    private val gsmArenaRepository by lazy { GsmArenaRepository.getInstance(appContext) }

    private val meiboCache = object : LruCache<String, SearchResolutionResult<ProductItem>>(48) {}
    private val neMinuteCache = object : LruCache<String, SearchResolutionResult<NEMinuteItem>>(48) {}

    /** Combined in-memory model catalog for Rambler Voice Search hypothesis resolution. */
    val indexedModels = CopyOnWriteArraySet<String>()

    private val _uiState = MutableStateFlow(UnifiedSearchUiState())
    val uiState: StateFlow<UnifiedSearchUiState> = _uiState.asStateFlow()

    private val safeHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            Log.e(UNIFIED_VM_TAG, "Unhandled coroutine error", throwable)
        }
    }

    private var searchMasterJob: Job? = null
    private var aiJob: Job? = null
    private var meiboJob: Job? = null
    private var neMinuteJob: Job? = null
    private var autocompleteJob: Job? = null

    init {
        hydrateCacheThenRefreshInBackground()
    }

    private fun hydrateCacheThenRefreshInBackground() {
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            coroutineScope {
                val seedDbJob = async {
                    gsmArenaRepository.ensureOfflineDbSeeded()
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
                seedDbJob.await()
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

    fun buildExternalAiPrompt(query: String): String = aiRepository.buildExternalAiPrompt(query)

    fun getVoiceSearchCatalogSnapshot(): Set<String> {
        val state = _uiState.value
        val out = LinkedHashSet<String>(indexedModels.size + 64)
        out.addAll(indexedModels)
        state.meiboProducts.forEach { out.addAll(it.mobiles) }
        state.neMinuteItems.forEach { item ->
            out.addAll(item.compatibleDevices)
            item.deviceGroups.forEach { g -> out.addAll(g.devices) }
        }
        out.addAll(
            listOf(
                "vivo T5", "vivo T2 Pro 5G", "Nothing Phone 3a Pro", "Redmi Note 14 Pro",
                "Samsung Galaxy A56", "OnePlus 13R", "iPhone 16", "iPad Air 11", "Redmi Pad Pro"
            )
        )
        return out
    }

    /**
     * Continuous, zero-hang Phone & Tablet autocomplete:
     * 1. Immediately (0ms) emits offline/Room matches (with progressive prefix fallback so the list
     *    never collapses into a blank "SEARCHING GSMArena..." box).
     * 2. After a fast 100ms debounce, fetches live GSMArena matches (2.5s timeout + progressive prefix
     *    fallback + 150-entry LruCache) and merges them seamlessly into up to 25 ranked items.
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
            // Stage 1: Instant 0ms offline Room lookup (with progressive fallback if full string has 0 hits)
            val localHits = gsmArenaRepository.searchLocalAutocomplete(
                query = trimmed,
                limit = 25,
                filter = DeviceTypeFilter.ALL
            )

            // Never clear existing matches into a blank box while live hits are fetching
            _uiState.update { state ->
                val displayNow = if (localHits.isNotEmpty()) localHits else state.autocompleteSuggestions
                state.copy(
                    autocompleteSuggestions = displayNow,
                    isLiveAutocompleteLoading = isOnline,
                    showAutocompleteDropdown = displayNow.isNotEmpty() || isOnline
                )
            }

            if (!isOnline) {
                _uiState.update {
                    it.copy(
                        autocompleteSuggestions = localHits,
                        isLiveAutocompleteLoading = false,
                        showAutocompleteDropdown = localHits.isNotEmpty()
                    )
                }
                return@launch
            }

            // Stage 2: Fast 100ms debounce before querying live GSMArena
            delay(100L)

            val liveHits = try {
                gsmArenaRepository.searchLiveAutocomplete(trimmed, limit = 20)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }

            val merged = LinkedHashMap<String, AutocompletePhoneItem>(localHits.size + liveHits.size)
            localHits.forEach { merged[it.modelKey] = it }
            liveHits.forEach { live ->
                val existing = merged[live.modelKey]
                if (existing == null) {
                    merged[live.modelKey] = live
                } else if (existing.imageUrl.isBlank() && live.imageUrl.isNotBlank()) {
                    merged[live.modelKey] = existing.copy(
                        imageUrl = live.imageUrl,
                        gsmArenaUrl = existing.gsmArenaUrl.ifBlank { live.gsmArenaUrl }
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

    fun selectAutocompletePhone(item: AutocompletePhoneItem) {
        val model = item.model.trim()
        if (model.isEmpty()) return
        searchAll(
            query = model,
            bypassCache = false,
            preferredGsmArenaUrl = item.gsmArenaUrl.ifBlank { null }
        )
    }

    /**
     * Single Search Triggers All 3 Engines Simultaneously via coroutineScope { async ... }:
     *   - Top: AI Response & Device Spec
     *   - Bottom Tab 1: Meibo Catalog API
     *   - Bottom Tab 2: NE-Minute Catalog API
     * Cancels any stale jobs immediately so rapid queries stay silky fast.
     */
    fun searchAll(
        query: String,
        bypassCache: Boolean = false,
        preferredGsmArenaUrl: String? = null,
        preferenceOverride: AiModelPreference? = null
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

        val pref = preferenceOverride ?: _uiState.value.aiModelPreference
        val currentCategoryId = _uiState.value.selectedMeiboCategoryId
        _uiState.update {
            it.copy(
                activeQuery = q,
                hasSearched = true,
                aiModelPreference = pref
            )
        }

        searchMasterJob?.cancel()
        aiJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()

        searchMasterJob = viewModelScope.launch(Dispatchers.IO + safeHandler) {
            coroutineScope {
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
                _uiState.update { it.copy(aiState = AiResponseUiState.Success(cached)) }
                return
            }
        }

        _uiState.update {
            it.copy(
                aiState = AiResponseUiState.Loading(
                    query = query,
                    stageAiName = "Glass Finder AI",
                    stageSubtitle = "Checking factory molds, screen specs & retail consensus..."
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
            _uiState.update { it.copy(aiState = AiResponseUiState.Success(response)) }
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
        val q = _uiState.value.activeQuery.trim()
        if (q.isNotEmpty()) {
            launchAiLookup(
                query = q,
                preference = _uiState.value.aiModelPreference,
                bypassCache = true,
                preferredGsmArenaUrl = null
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
            searchAll(query = q, bypassCache = true)
        } else if (state.selectedMeiboCategoryId.isNotEmpty()) {
            launchMeiboLookup(query = "", categoryId = state.selectedMeiboCategoryId, bypassCache = true)
        } else {
            hydrateCacheThenRefreshInBackground()
        }
    }

    fun resetAll() {
        searchMasterJob?.cancel()
        aiJob?.cancel()
        meiboJob?.cancel()
        neMinuteJob?.cancel()
        autocompleteJob?.cancel()
        val preservedCategories = _uiState.value.meiboCategories
        val preservedPref = _uiState.value.aiModelPreference
        val preservedFilter = _uiState.value.autocompleteDeviceFilter
        _uiState.value = UnifiedSearchUiState(
            meiboCategories = preservedCategories,
            aiModelPreference = preservedPref,
            autocompleteDeviceFilter = preservedFilter
        )
    }
}
