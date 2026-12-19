package com.glassfinderpro.aakif

import android.app.Application
import android.util.LruCache
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class NEMinuteViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val scraper by lazy { NEMinuteScraper(appContext) }
    private val searchCache = object : LruCache<String, SearchResolutionResult<NEMinuteItem>>(48) {}
    val indexedDevices = java.util.concurrent.CopyOnWriteArraySet<String>()

    private val _items = MutableStateFlow<List<NEMinuteItem>>(emptyList())
    val items: StateFlow<List<NEMinuteItem>> = _items.asStateFlow()

    private val _searchResolution = MutableStateFlow<SearchResolutionInfo?>(null)
    val searchResolution: StateFlow<SearchResolutionInfo?> = _searchResolution.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private var currentSearchJob: Job? = null

    init {
        CatalogCorrections.init(appContext)
    }

    private fun performSearch(query: String, bypassCache: Boolean = false) {
        val q = query.trim()

        if (q.isEmpty()) {
            _items.value = emptyList()
            _searchResolution.value = null
            _isLoading.value = false
            return
        }

        val cacheKey = SmartQueryEngine.normalizeAlphanumeric(q)
        val cached = if (!bypassCache) searchCache.get(cacheKey) else null

        // Stale-While-Revalidate: show cached items instantly!
        if (cached != null) {
            _items.value = cached.items
            _searchResolution.value = cached.toInfo()
            _isLoading.value = false
            _error.value = null
        }

        val searchHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
            _isLoading.value = false
            if (cached == null) {
                _error.value = "Failed to load: ${throwable.localizedMessage ?: "Connection error"}"
            }
        }
        currentSearchJob?.cancel()
        currentSearchJob = viewModelScope.launch(Dispatchers.IO + searchHandler) {
            if (cached == null) {
                _isLoading.value = true
            }
            _error.value = null
            try {
                val resolution = scraper.scrapeWithSmartFallback(
                    keyword = q,
                    bypassCache = bypassCache
                )

                // Index devices into memory
                resolution.items.forEach { item ->
                    indexedDevices.addAll(item.compatibleDevices)
                    item.deviceGroups.forEach { g -> indexedDevices.addAll(g.devices) }
                }

                if (resolution.items.isNotEmpty()) {
                    searchCache.put(cacheKey, resolution)
                }

                _items.value = resolution.items
                _searchResolution.value = resolution.toInfo()
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    if (cached == null) {
                        _error.value = if (NetworkHelper.isNetworkOrIpIssue(e)) {
                            "NETWORK_IP_ISSUE"
                        } else {
                            "Failed to load: ${e.localizedMessage ?: "Connection error"}"
                        }
                    }
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun updateInputText(text: String) {
        _inputText.value = text
        if (text.trim().isEmpty()) {
            currentSearchJob?.cancel()
            _searchQuery.value = ""
            _items.value = emptyList()
            _searchResolution.value = null
            _isLoading.value = false
        }
    }

    fun searchWithQuery(query: String, bypassCache: Boolean = false) {
        val q = query.trim()
        _inputText.value = q
        _searchQuery.value = q
        if (q.isEmpty()) {
            currentSearchJob?.cancel()
            _items.value = emptyList()
            _searchResolution.value = null
            _isLoading.value = false
            return
        }
        performSearch(q, bypassCache = bypassCache)
    }

    fun triggerSearch() {
        val query = _inputText.value.trim()
        _searchQuery.value = query
        if (query.isEmpty()) {
            currentSearchJob?.cancel()
            _items.value = emptyList()
            _searchResolution.value = null
            _isLoading.value = false
            return
        }
        performSearch(query)
    }

    fun resetState() {
        currentSearchJob?.cancel()
        _inputText.value = ""
        _searchQuery.value = ""
        _items.value = emptyList()
        _searchResolution.value = null
        _isLoading.value = false
    }

    fun refresh() {
        searchCache.evictAll()
        scraper.clearCache()
        SmartQueryEngine.clearResolvedCache()
        performSearch(_searchQuery.value, bypassCache = true)
    }
}
