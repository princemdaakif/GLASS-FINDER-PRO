package com.glassfinderpro.aakif

import android.app.Application
import android.util.LruCache
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MeiboViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository by lazy { WeilitelRepository() }
    private val searchCache = object : LruCache<String, SearchResolutionResult<ProductItem>>(48) {}
    val indexedModels = java.util.concurrent.CopyOnWriteArraySet<String>()

    private val _categories = MutableStateFlow<List<CategoryItem>>(emptyList())
    val categories: StateFlow<List<CategoryItem>> = _categories.asStateFlow()

    private val _products = MutableStateFlow<List<ProductItem>>(emptyList())
    val products: StateFlow<List<ProductItem>> = _products.asStateFlow()

    private val _searchResolution = MutableStateFlow<SearchResolutionInfo?>(null)
    val searchResolution: StateFlow<SearchResolutionInfo?> = _searchResolution.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _selectedCategoryId = MutableStateFlow("")
    val selectedCategoryId: StateFlow<String> = _selectedCategoryId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private var currentSearchJob: Job? = null

    init {
        CatalogCorrections.init(appContext)
        // Cold start: hydrate disk caches off main thread and refresh categories in parallel.
        hydrateCacheThenRefreshInBackground()

        val collectorHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }
        viewModelScope.launch(collectorHandler) {
            _selectedCategoryId
                .drop(1)
                .collect { categoryId ->
                    if (_inputText.value.trim().isNotEmpty() || categoryId.isNotEmpty()) {
                        performSearch(_inputText.value.trim(), categoryId)
                    } else {
                        currentSearchJob?.cancel()
                        _products.value = emptyList()
                        _searchResolution.value = null
                        _isLoading.value = false
                    }
                }
        }
    }

    private fun hydrateCacheThenRefreshInBackground() {
        val safeHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            coroutineScope {
                val diskCatsJob = async {
                    val memCats = repository.getCachedCategories()
                    if (!memCats.isNullOrEmpty()) {
                        _categories.value = memCats
                    } else {
                        val cachedCats = repository.loadCategoriesFromDisk(appContext)
                        if (cachedCats.isNotEmpty() && _categories.value.isEmpty()) {
                            _categories.value = cachedCats
                        }
                    }
                }
                val diskProductsJob = async {
                    val cachedProducts = repository.loadProductsSnapshotFromDisk(appContext)
                    if (cachedProducts.isNotEmpty()) {
                        cachedProducts.forEach { indexedModels.addAll(it.mobiles) }
                    }
                }
                diskCatsJob.await()
                diskProductsJob.await()
            }

            // Refresh categories in the background without blocking UI startup
            try {
                val freshCats = repository.fetchCategories(forceRefresh = true, context = appContext)
                if (freshCats.isNotEmpty()) {
                    _categories.value = freshCats
                    repository.saveCategoriesToDisk(appContext, freshCats)
                }
            } catch (e: Exception) {
                if (_categories.value.isEmpty()) {
                    _error.value = "Failed to load categories: ${e.localizedMessage}"
                }
            }
        }
    }

    private fun performSearch(query: String, categoryId: String, bypassCache: Boolean = false) {
        val q = query.trim()

        if (q.isEmpty() && categoryId.isEmpty()) {
            _products.value = emptyList()
            _searchResolution.value = null
            _isLoading.value = false
            return
        }

        val cacheKey = "$categoryId|${SmartQueryEngine.normalizeAlphanumeric(q)}"
        val cached = if (!bypassCache) searchCache.get(cacheKey) else null

        // Stale-While-Revalidate: serve cached result instantly!
        if (cached != null) {
            _products.value = cached.items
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
                if (q.isEmpty()) {
                    _searchResolution.value = null
                }
            }
            _error.value = null
            try {
                val resolution = repository.searchProductsSmart(
                    context = appContext,
                    categoryId = categoryId,
                    keyword = q,
                    bypassCache = bypassCache
                )

                // Index models in memory for instant voice/autocomplete matching
                resolution.items.forEach { product ->
                    indexedModels.addAll(product.mobiles)
                }

                if (resolution.items.isNotEmpty()) {
                    searchCache.put(cacheKey, resolution)
                    repository.saveProductsSnapshotToDisk(appContext, resolution.items)
                }

                _products.value = resolution.items
                _searchResolution.value = if (q.isNotEmpty()) resolution.toInfo() else null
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

    fun loadCategories() {
        val safeHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
            if (_categories.value.isEmpty()) {
                _error.value = "Failed to load categories: ${throwable.localizedMessage}"
            }
        }
        viewModelScope.launch(Dispatchers.IO + safeHandler) {
            try {
                val cats = repository.fetchCategories(forceRefresh = true, context = appContext)
                if (cats.isNotEmpty()) {
                    _categories.value = cats
                    repository.saveCategoriesToDisk(appContext, cats)
                }
            } catch (e: Exception) {
                if (_categories.value.isEmpty()) {
                    _error.value = "Failed to load categories: ${e.localizedMessage}"
                }
            }
        }
    }

    fun selectCategory(categoryId: String) {
        _selectedCategoryId.value = categoryId
    }

    fun updateInputText(text: String) {
        _inputText.value = text
        if (text.trim().isEmpty()) {
            currentSearchJob?.cancel()
            _searchQuery.value = ""
            _products.value = emptyList()
            _searchResolution.value = null
            _isLoading.value = false
        }
    }

    fun searchWithQuery(query: String, bypassCache: Boolean = false) {
        val q = query.trim()
        _inputText.value = q
        _searchQuery.value = q
        if (q.isEmpty() && _selectedCategoryId.value.isEmpty()) {
            currentSearchJob?.cancel()
            _products.value = emptyList()
            _searchResolution.value = null
            _isLoading.value = false
            return
        }
        performSearch(q, _selectedCategoryId.value, bypassCache = bypassCache)
    }

    fun triggerSearch() {
        val query = _inputText.value.trim()
        _searchQuery.value = query
        if (query.isEmpty() && _selectedCategoryId.value.isEmpty()) {
            currentSearchJob?.cancel()
            _products.value = emptyList()
            _searchResolution.value = null
            _isLoading.value = false
            return
        }
        performSearch(query, _selectedCategoryId.value)
    }

    fun resetState() {
        currentSearchJob?.cancel()
        _inputText.value = ""
        _searchQuery.value = ""
        _selectedCategoryId.value = ""
        _products.value = emptyList()
        _searchResolution.value = null
        _isLoading.value = false
    }

    fun refresh() {
        searchCache.evictAll()
        repository.clearProductCache()
        SmartQueryEngine.clearResolvedCache()
        val q = _searchQuery.value
        val cat = _selectedCategoryId.value
        if (q.isBlank() && cat.isEmpty()) {
            hydrateCacheThenRefreshInBackground()
        } else {
            performSearch(q, cat, bypassCache = true)
        }
    }
}
