package com.glassfinderpro.aakif

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class MeiboViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = WeilitelRepository()
    private val searchCache = ConcurrentHashMap<String, List<ProductItem>>()
    val indexedModels = java.util.concurrent.CopyOnWriteArraySet<String>()

    private val _categories = MutableStateFlow<List<CategoryItem>>(repository.getCachedCategories() ?: emptyList())
    val categories: StateFlow<List<CategoryItem>> = _categories.asStateFlow()

    private val _products = MutableStateFlow<List<ProductItem>>(emptyList())
    val products: StateFlow<List<ProductItem>> = _products.asStateFlow()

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
        // Cold start: immediately show cached categories from disk and warm autocomplete index,
        // then refresh categories in the background. Keep product results empty until the user
        // searches or selects a specific category.
        hydrateCacheThenRefreshInBackground()

        viewModelScope.launch {
            _selectedCategoryId
                .drop(1)
                .collect { categoryId ->
                    if (_inputText.value.trim().isNotEmpty() || categoryId.isNotEmpty()) {
                        performSearch(_inputText.value.trim(), categoryId)
                    } else {
                        currentSearchJob?.cancel()
                        _products.value = emptyList()
                        _isLoading.value = false
                    }
                }
        }
    }

    private fun hydrateCacheThenRefreshInBackground() {
        viewModelScope.launch(Dispatchers.IO) {
            // 1. Show cached categories immediately from disk (no main-thread I/O)
            val cachedCats = repository.loadCategoriesFromDisk(appContext)
            if (cachedCats.isNotEmpty() && _categories.value.isEmpty()) {
                _categories.value = cachedCats
            }

            // Warm autocomplete suggestions from disk cache without populating the visible list
            val cachedProducts = repository.loadProductsSnapshotFromDisk(appContext)
            if (cachedProducts.isNotEmpty()) {
                cachedProducts.forEach { indexedModels.addAll(it.mobiles) }
            }

            // 2. Refresh categories in the background
            try {
                val freshCats = repository.fetchCategories(forceRefresh = true)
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

    private fun normalize(str: String): String {
        return str.lowercase().filter { it.isLetterOrDigit() }
    }

    private fun performSearch(query: String, categoryId: String) {
        val q = query.trim()
        val qLower = q.lowercase()

        if (q.isEmpty() && categoryId.isEmpty()) {
            _products.value = emptyList()
            _isLoading.value = false
            return
        }

        val cacheKey = "$categoryId|${normalize(qLower)}"
        val cached = searchCache[cacheKey]

        // Stale-While-Revalidate: serve cached result instantly!
        if (cached != null) {
            _products.value = cached
            _isLoading.value = false
            _error.value = null
        }

        currentSearchJob?.cancel()
        currentSearchJob = viewModelScope.launch(Dispatchers.IO) {
            if (cached == null) {
                _isLoading.value = true
            }
            _error.value = null
            try {
                val results = repository.fetchProducts(
                    categoryId = categoryId,
                    keyword = q,
                    pageIndex = 1
                )

                // Index models in memory for instant matching
                results.forEach { product ->
                    indexedModels.addAll(product.mobiles)
                }

                val qClean = normalize(qLower)
                val terms = qLower.split("\\s+".toRegex()).filter { it.length >= 2 }

                val matchingResults = if (q.isNotEmpty()) {
                    results.filter { product ->
                        val titleLower = product.title.lowercase()
                        val titleClean = normalize(titleLower)
                        val titleMatches = titleLower.contains(qLower) || (qClean.isNotEmpty() && titleClean.contains(qClean))

                        val mobileMatches = product.mobiles.any { mob ->
                            val mobLower = mob.lowercase()
                            val mobClean = normalize(mobLower)
                            mobLower.contains(qLower) || (qClean.isNotEmpty() && mobClean.contains(qClean)) ||
                                    (terms.isNotEmpty() && terms.all { mobLower.contains(it) })
                        }

                        val termsMatch = terms.isNotEmpty() && terms.all { term ->
                            titleLower.contains(term) || product.mobiles.any { it.lowercase().contains(term) }
                        }

                        titleMatches || mobileMatches || termsMatch
                    }
                } else {
                    results
                }

                val ranked = matchingResults.sortedByDescending { product ->
                    var score = 0
                    val titleLower = product.title.lowercase()
                    val titleClean = normalize(titleLower)

                    if (titleLower == qLower || (qClean.isNotEmpty() && titleClean == qClean)) score += 100
                    else if (titleLower.contains(qLower) || (qClean.isNotEmpty() && titleClean == qClean)) score += 50

                    val exactMobileMatch = product.mobiles.any {
                        it.lowercase() == qLower || (qClean.isNotEmpty() && normalize(it) == qClean)
                    }
                    if (exactMobileMatch) score += 80
                    else if (product.mobiles.any { it.lowercase().contains(qLower) }) score += 40

                    terms.forEach { term ->
                        if (titleLower.contains(term)) score += 5
                        if (product.mobiles.any { it.lowercase().contains(term) }) score += 5
                    }
                    score
                }

                searchCache[cacheKey] = ranked
                _products.value = ranked
                if (ranked.isNotEmpty()) {
                    repository.saveProductsSnapshotToDisk(appContext, ranked)
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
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
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cats = repository.fetchCategories(forceRefresh = true)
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
            _isLoading.value = false
        }
    }

    fun searchWithQuery(query: String) {
        val q = query.trim()
        _inputText.value = q
        _searchQuery.value = q
        if (q.isEmpty() && _selectedCategoryId.value.isEmpty()) {
            currentSearchJob?.cancel()
            _products.value = emptyList()
            _isLoading.value = false
            return
        }
        performSearch(q, _selectedCategoryId.value)
    }

    fun triggerSearch() {
        val query = _inputText.value.trim()
        _searchQuery.value = query
        if (query.isEmpty() && _selectedCategoryId.value.isEmpty()) {
            currentSearchJob?.cancel()
            _products.value = emptyList()
            _isLoading.value = false
            return
        }
        performSearch(query, _selectedCategoryId.value)
    }

    fun resetState() {
        _inputText.value = ""
        _searchQuery.value = ""
        _selectedCategoryId.value = ""
        _products.value = emptyList()
        _isLoading.value = false
    }

    fun refresh() {
        searchCache.clear()
        val q = _searchQuery.value
        val cat = _selectedCategoryId.value
        if (q.isBlank() && cat.isEmpty()) {
            hydrateCacheThenRefreshInBackground()
        } else {
            performSearch(q, cat)
        }
    }
}
