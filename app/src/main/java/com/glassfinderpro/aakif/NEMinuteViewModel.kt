package com.glassfinderpro.aakif

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class NEMinuteViewModel(application: Application) : AndroidViewModel(application) {
    private val scraper = NEMinuteScraper()
    private val database by lazy { AppDatabase.getDatabase(application) }
    private val searchCache = ConcurrentHashMap<String, List<NEMinuteItem>>()
    val indexedDevices = java.util.concurrent.CopyOnWriteArraySet<String>()

    private val _items = MutableStateFlow<List<NEMinuteItem>>(emptyList())
    val items: StateFlow<List<NEMinuteItem>> = _items.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private var currentSearchJob: Job? = null

    private fun normalize(str: String): String {
        return str.lowercase().filter { it.isLetterOrDigit() }
    }

    private fun filterItemForQuery(item: NEMinuteItem, query: String): NEMinuteItem {
        val qLower = query.trim().lowercase()
        val qClean = normalize(qLower)
        val terms = qLower.split("\\s+".toRegex()).filter { it.length >= 2 }
        val cleanTerms = terms.map { normalize(it) }.filter { it.isNotEmpty() }

        fun deviceMatches(dev: String): Boolean {
            val devLower = dev.lowercase()
            val devClean = normalize(devLower)
            if (devLower.contains(qLower) || (qClean.isNotEmpty() && devClean.contains(qClean))) return true
            if (terms.size > 1) {
                if (terms.all { devLower.contains(it) }) return true
                if (cleanTerms.isNotEmpty() && cleanTerms.all { devClean.contains(it) }) return true
            }
            return false
        }

        if (item.deviceGroups.isNotEmpty()) {
            val matchingGroups = item.deviceGroups.mapNotNull { group ->
                val hasMatchingDevice = group.devices.any { deviceMatches(it) }
                val groupNameMatches = group.groupName.lowercase().contains(qLower) ||
                        (qClean.isNotEmpty() && normalize(group.groupName).contains(qClean))

                if (hasMatchingDevice || groupNameMatches) {
                    val sortedDevices = group.devices.sortedByDescending { deviceMatches(it) }
                    group.copy(devices = sortedDevices)
                } else {
                    null
                }
            }

            if (matchingGroups.isNotEmpty()) {
                return item.copy(
                    deviceGroups = matchingGroups,
                    compatibleDevices = matchingGroups.flatMap { it.devices }
                )
            }
        }

        val sortedDevices = item.compatibleDevices.sortedByDescending { deviceMatches(it) }
        return item.copy(compatibleDevices = sortedDevices)
    }

    private fun isNEMinuteItemMatch(item: NEMinuteItem, query: String): Boolean {
        val qTrimmed = query.trim()
        if (qTrimmed.isEmpty()) return false

        val qLower = qTrimmed.lowercase()
        val qClean = normalize(qLower)

        if (item.title.lowercase().contains(qLower)) return true
        if (qClean.isNotEmpty() && normalize(item.title).contains(qClean)) return true
        if (item.type.lowercase().contains(qLower)) return true

        val terms = qLower.split("\\s+".toRegex()).filter { it.length >= 2 }
        val cleanTerms = terms.map { normalize(it) }.filter { it.isNotEmpty() }

        val allDevices = if (item.deviceGroups.isNotEmpty()) {
            item.deviceGroups.flatMap { it.devices }
        } else {
            item.compatibleDevices
        }

        for (device in allDevices) {
            val devLower = device.lowercase()
            if (devLower.contains(qLower)) return true

            val devClean = normalize(devLower)
            if (qClean.isNotEmpty() && devClean.contains(qClean)) return true

            if (terms.size > 1) {
                if (terms.all { devLower.contains(it) }) return true
                if (cleanTerms.isNotEmpty() && cleanTerms.all { devClean.contains(it) }) return true

                val combined = "${item.title} $device".lowercase()
                if (terms.all { combined.contains(it) }) return true
            }
        }

        if (terms.size > 1 && terms.all { item.title.lowercase().contains(it) }) {
            return true
        }

        return false
    }

    private fun calculateRelevanceScore(item: NEMinuteItem, query: String): Int {
        val qLower = query.trim().lowercase()
        val qClean = normalize(qLower)
        var score = 0

        val titleLower = item.title.lowercase()
        val titleClean = normalize(titleLower)

        if (titleLower == qLower || (qClean.isNotEmpty() && titleClean == qClean)) {
            score += 500
        } else if (titleLower.startsWith(qLower) || (qClean.isNotEmpty() && titleClean.startsWith(qClean))) {
            score += 300
        } else if (titleLower.contains(qLower) || (qClean.isNotEmpty() && titleClean.contains(qClean))) {
            score += 150
        }

        val allDevices = if (item.deviceGroups.isNotEmpty()) {
            item.deviceGroups.flatMap { it.devices }
        } else {
            item.compatibleDevices
        }

        for (dev in allDevices) {
            val devLower = dev.lowercase()
            val devClean = normalize(devLower)

            if (devLower == qLower || (qClean.isNotEmpty() && devClean == qClean)) {
                score += 400
                break
            } else if (devLower.startsWith(qLower) || (qClean.isNotEmpty() && devClean.startsWith(qClean))) {
                score += 250
            } else if (devLower.contains(qLower) || (qClean.isNotEmpty() && devClean.contains(qClean))) {
                score += 100
            }
        }

        val terms = qLower.split("\\s+".toRegex()).filter { it.length >= 2 }
        terms.forEach { term ->
            if (titleLower.contains(term)) score += 15
            if (allDevices.any { it.lowercase().contains(term) }) score += 15
        }

        return score
    }

    private fun performSearch(query: String) {
        val q = query.trim()
        val qLower = q.lowercase()

        if (q.isEmpty()) {
            _items.value = emptyList()
            _isLoading.value = false
            return
        }

        val cacheKey = normalize(qLower)
        val cached = searchCache[cacheKey]

        // Stale-While-Revalidate: show cached items instantly!
        if (cached != null) {
            _items.value = cached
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
                val results = scraper.scrapeProductModels(q)

                // Index devices into memory
                results.forEach { item ->
                    indexedDevices.addAll(item.compatibleDevices)
                    item.deviceGroups.forEach { g -> indexedDevices.addAll(g.devices) }
                }

                val matchingResults = results
                    .filter { isNEMinuteItemMatch(it, q) }
                    .map { filterItemForQuery(it, q) }
                val ranked = matchingResults.sortedByDescending { calculateRelevanceScore(it, q) }

                searchCache[cacheKey] = ranked
                _items.value = ranked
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

    fun updateInputText(text: String) {
        _inputText.value = text
        if (text.trim().isEmpty()) {
            currentSearchJob?.cancel()
            _searchQuery.value = ""
            _items.value = emptyList()
            _isLoading.value = false
        }
    }

    fun searchWithQuery(query: String) {
        val q = query.trim()
        _inputText.value = q
        _searchQuery.value = q
        if (q.isEmpty()) {
            currentSearchJob?.cancel()
            _items.value = emptyList()
            _isLoading.value = false
            return
        }
        performSearch(q)
    }

    fun triggerSearch() {
        val query = _inputText.value.trim()
        _searchQuery.value = query
        if (query.isEmpty()) {
            currentSearchJob?.cancel()
            _items.value = emptyList()
            _isLoading.value = false
            return
        }
        performSearch(query)
    }

    fun resetState() {
        _inputText.value = ""
        _searchQuery.value = ""
        _items.value = emptyList()
        _isLoading.value = false
    }

    fun refresh() {
        searchCache.clear()
        performSearch(_searchQuery.value)
    }
}
