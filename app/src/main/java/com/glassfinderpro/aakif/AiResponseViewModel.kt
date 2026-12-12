package com.glassfinderpro.aakif

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val AI_VM_TAG = "AiResponseViewModel"

@Immutable
sealed interface AiResponseUiState {
    data object Idle : AiResponseUiState

    data class Loading(
        val query: String,
        val stageAiName: String,
        val stageSubtitle: String
    ) : AiResponseUiState

    data class Success(
        val response: AiCompatibilityResponse
    ) : AiResponseUiState

    data class Error(
        val query: String,
        val message: String
    ) : AiResponseUiState
}

/**
 * ViewModel for the 3-Source Fusion AI Response tab (GSMArena + Meibo + NE-Minute).
 * - Uses in-memory LruCache + Room DeviceSpec cache for instant lookups.
 * - Lazily resolves missing sibling thumbnails in background batches so the 3-column photo grid fills in live.
 * - Persists technician fit votes ("Yes, it fits" / "No, wrong group") and excluded sibling models in Room.
 */
class AiResponseViewModel(application: Application) : AndroidViewModel(application) {

    private val repository by lazy { AiResponseRepository(application.applicationContext) }
    private val gsmArenaRepository by lazy { GsmArenaRepository.getInstance(application.applicationContext) }

    private val _uiState = MutableStateFlow<AiResponseUiState>(AiResponseUiState.Idle)
    val uiState: StateFlow<AiResponseUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _modelPreference = MutableStateFlow(AiModelPreference.AUTO)
    val modelPreference: StateFlow<AiModelPreference> = _modelPreference.asStateFlow()

    private var activeJob: Job? = null
    private var thumbnailEnrichJob: Job? = null

    fun setModelPreference(preference: AiModelPreference) {
        if (_modelPreference.value != preference) {
            _modelPreference.value = preference
        }
    }

    fun buildExternalAiPrompt(query: String): String = repository.buildExternalAiPrompt(query)

    fun updateInputText(text: String) {
        val trimmed = text.trim()
        if (!trimmed.equals(_searchQuery.value, ignoreCase = true)) {
            activeJob?.cancel()
            thumbnailEnrichJob?.cancel()
        }
        if (trimmed.isEmpty()) {
            resetState()
        }
    }

    fun searchWithAutocompleteItem(item: AutocompletePhoneItem) {
        searchWithQuery(
            query = item.model,
            bypassCache = false,
            preferredGsmArenaUrl = item.gsmArenaUrl.ifBlank { null }
        )
    }

    fun searchWithQuery(
        query: String,
        bypassCache: Boolean = false,
        preferenceOverride: AiModelPreference? = null,
        preferredGsmArenaUrl: String? = null
    ) {
        val q = query.trim()
        if (q.isEmpty()) {
            resetState()
            return
        }

        val pref = preferenceOverride ?: _modelPreference.value
        _modelPreference.value = pref
        _searchQuery.value = q

        if (!bypassCache && preferredGsmArenaUrl.isNullOrBlank()) {
            val existing = _uiState.value
            if (existing is AiResponseUiState.Success &&
                SmartQueryEngine.normalizeModelKeyForMatch(existing.response.query) ==
                SmartQueryEngine.normalizeModelKeyForMatch(q)
            ) {
                return
            }
            repository.getCachedResponse(q, pref)?.let { cached ->
                activeJob?.cancel()
                _uiState.value = AiResponseUiState.Success(cached)
                launchBackgroundThumbnailEnrichment(cached)
                return
            }
        }

        activeJob?.cancel()
        thumbnailEnrichJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = AiResponseUiState.Loading(
                query = q,
                stageAiName = AiResponseRepository.AI_NAME_THREE_SOURCE_FUSION,
                stageSubtitle = "Fusing GSMArena specs, Meibo & NE-Minute for \"$q\"..."
            )

            try {
                val response = repository.fetchCompatibilityResponse(
                    phoneModel = q,
                    preference = pref,
                    bypassCache = bypassCache,
                    preferredGsmArenaUrl = preferredGsmArenaUrl,
                    onStageChanged = { stageAiName, stageSubtitle ->
                        _uiState.value = AiResponseUiState.Loading(
                            query = q,
                            stageAiName = stageAiName,
                            stageSubtitle = stageSubtitle
                        )
                    }
                )
                _uiState.value = AiResponseUiState.Success(response)
                launchBackgroundThumbnailEnrichment(response)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "Unexpected error in 3-source compatibility lookup for '$q'", e)
                val norm = SmartQueryEngine.normalizeQueryForAi(q)
                val cleanModel = norm.coreQuery.ifBlank { q }
                _uiState.value = AiResponseUiState.Success(
                    AiCompatibilityResponse(
                        query = q,
                        normalizedQuery = cleanModel,
                        respondingAiName = AiResponseRepository.AI_NAME_EXACT_FIT,
                        respondingModelId = "exact-fit-lock",
                        matchedModels = emptyList(),
                        rawText = "",
                        latencyMs = 1L,
                        stageTag = AiResponseRepository.STAGE_EXACT_FIT_ONLY,
                        wasTypoCorrected = norm.wasTypoCorrected,
                        isFuzzyFallback = false,
                        fromCache = false,
                        masterModelName = cleanModel,
                        isExactFitOnly = true,
                        exactFitHint = AiResponseRepository.buildExactFitOnlyHint(cleanModel, null)
                    )
                )
            }
        }
    }

    /**
     * Resolves missing sibling thumbnails lazily in the background and streams them into the grid UI.
     */
    private fun launchBackgroundThumbnailEnrichment(response: AiCompatibilityResponse) {
        val missingModels = response.matchedItems
            .filter { it.imageUrl.isBlank() }
            .map { it.model }
        if (missingModels.isEmpty()) return

        thumbnailEnrichJob?.cancel()
        thumbnailEnrichJob = viewModelScope.launch {
            try {
                gsmArenaRepository.resolveMissingThumbnails(missingModels) { resolvedKey, imageUrl ->
                    _uiState.update { state ->
                        if (state !is AiResponseUiState.Success) return@update state
                        val curr = state.response
                        val updatedItems = curr.matchedItems.map { item ->
                            if (item.modelKey == resolvedKey && item.imageUrl.isBlank()) {
                                item.copy(imageUrl = imageUrl)
                            } else {
                                item
                            }
                        }
                        val updatedMasterImg = if (curr.masterImageUrl.isBlank() &&
                            SmartQueryEngine.normalizeModelKeyForMatch(curr.masterModelName) == resolvedKey
                        ) {
                            imageUrl
                        } else {
                            curr.masterImageUrl
                        }
                        val updatedHero = if (curr.heroSpec != null &&
                            curr.heroSpec.modelKey == resolvedKey &&
                            curr.heroSpec.imageUrl.isBlank()
                        ) {
                            curr.heroSpec.copy(imageUrl = imageUrl)
                        } else {
                            curr.heroSpec
                        }
                        state.copy(
                            response = curr.copy(
                                heroSpec = updatedHero,
                                masterImageUrl = updatedMasterImg,
                                matchedItems = updatedItems
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
            } catch (t: Throwable) {
                Log.d(AI_VM_TAG, "Background thumbnail enrichment skipped: ${t.message}")
            }
        }
    }

    fun voteFitYes() {
        val state = _uiState.value as? AiResponseUiState.Success ?: return
        val heroSpec = state.response.heroSpec ?: createVirtualHeroSpec(state.response)
        viewModelScope.launch {
            gsmArenaRepository.recordFitYes(heroSpec)
            _uiState.update { curr ->
                if (curr !is AiResponseUiState.Success) return@update curr
                val updatedHero = (curr.response.heroSpec ?: heroSpec).let {
                    it.copy(fitYesCount = it.fitYesCount + 1)
                }
                curr.copy(response = curr.response.copy(heroSpec = updatedHero))
            }
        }
    }

    fun voteFitNo() {
        val state = _uiState.value as? AiResponseUiState.Success ?: return
        val heroSpec = state.response.heroSpec ?: createVirtualHeroSpec(state.response)
        viewModelScope.launch {
            gsmArenaRepository.recordFitNo(heroSpec)
            _uiState.update { curr ->
                if (curr !is AiResponseUiState.Success) return@update curr
                val updatedHero = (curr.response.heroSpec ?: heroSpec).let {
                    it.copy(fitNoCount = it.fitNoCount + 1)
                }
                curr.copy(response = curr.response.copy(heroSpec = updatedHero))
            }
        }
    }

    fun excludeSiblingModel(modelName: String) {
        val state = _uiState.value as? AiResponseUiState.Success ?: return
        val heroSpec = state.response.heroSpec ?: createVirtualHeroSpec(state.response)
        val removeKey = SmartQueryEngine.normalizeModelKeyForMatch(modelName)
        if (removeKey.isEmpty()) return

        viewModelScope.launch {
            gsmArenaRepository.excludeSiblingModel(heroSpec, modelName)
            repository.clearCache()
            _uiState.update { curr ->
                if (curr !is AiResponseUiState.Success) return@update curr
                val r = curr.response
                val filteredItems = r.matchedItems.filterNot { !it.isSearched && it.modelKey == removeKey }
                val filteredNames = r.matchedModels.filterNot {
                    SmartQueryEngine.normalizeModelKeyForMatch(it) == removeKey
                }
                curr.copy(
                    response = r.copy(
                        matchedItems = filteredItems,
                        matchedModels = filteredNames,
                        rawText = filteredNames.joinToString("\n") { "- $it" },
                        excludedCount = r.excludedCount + 1
                    )
                )
            }
        }
    }

    fun restoreExcludedModels() {
        val state = _uiState.value as? AiResponseUiState.Success ?: return
        val heroSpec = state.response.heroSpec ?: return
        val currentQuery = state.response.query
        viewModelScope.launch {
            gsmArenaRepository.restoreExcludedModels(heroSpec)
            repository.clearCache()
            searchWithQuery(currentQuery, bypassCache = true)
        }
    }

    private fun createVirtualHeroSpec(resp: AiCompatibilityResponse): DeviceSpecEntity {
        val model = resp.normalizedQuery.ifBlank { resp.query }
        return DeviceSpecEntity(
            modelKey = SmartQueryEngine.normalizeModelKeyForMatch(model),
            model = model,
            brand = GsmArenaRepository.extractBrandFromModel(model),
            imageUrl = resp.masterImageUrl
        )
    }

    fun refresh() {
        val current = _searchQuery.value.trim()
        if (current.isNotEmpty()) {
            searchWithQuery(current, bypassCache = true)
        }
    }

    fun clearCache() {
        repository.clearCache()
    }

    fun resetState() {
        activeJob?.cancel()
        thumbnailEnrichJob?.cancel()
        _searchQuery.value = ""
        _uiState.value = AiResponseUiState.Idle
    }
}
