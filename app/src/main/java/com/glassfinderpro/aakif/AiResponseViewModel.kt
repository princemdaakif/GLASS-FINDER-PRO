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
 * ViewModel for the keyless, tokenless, unlimited AI Response tab.
 * - Uses in-memory LruCache for instant repeat lookups.
 * - Immediately cancels any in-flight job when the user types or submits a new query.
 */
class AiResponseViewModel(application: Application) : AndroidViewModel(application) {

    private val repository by lazy { AiResponseRepository(application.applicationContext) }

    private val _uiState = MutableStateFlow<AiResponseUiState>(AiResponseUiState.Idle)
    val uiState: StateFlow<AiResponseUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _modelPreference = MutableStateFlow(AiModelPreference.AUTO)
    val modelPreference: StateFlow<AiModelPreference> = _modelPreference.asStateFlow()

    private var activeJob: Job? = null

    fun setModelPreference(preference: AiModelPreference) {
        if (_modelPreference.value != preference) {
            _modelPreference.value = preference
        }
    }

    fun buildExternalAiPrompt(query: String): String = repository.buildExternalAiPrompt(query)

    fun updateInputText(text: String) {
        val trimmed = text.trim()
        // Cancel any in-flight lookup immediately when the user edits the query
        if (!trimmed.equals(_searchQuery.value, ignoreCase = true)) {
            activeJob?.cancel()
        }
        if (trimmed.isEmpty()) {
            resetState()
        }
    }

    fun searchWithQuery(
        query: String,
        bypassCache: Boolean = false,
        preferenceOverride: AiModelPreference? = null
    ) {
        val q = query.trim()
        if (q.isEmpty()) {
            resetState()
            return
        }

        val pref = preferenceOverride ?: _modelPreference.value
        _modelPreference.value = pref
        _searchQuery.value = q

        // Instant in-memory cache check
        if (!bypassCache) {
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
                return
            }
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = AiResponseUiState.Loading(
                query = q,
                stageAiName = AiResponseRepository.AI_NAME_VERIFIED_TWIN,
                stageSubtitle = "Analyzing \"$q\"..."
            )

            try {
                val response = repository.fetchCompatibilityResponse(
                    phoneModel = q,
                    preference = pref,
                    bypassCache = bypassCache,
                    onStageChanged = { stageAiName, stageSubtitle ->
                        _uiState.value = AiResponseUiState.Loading(
                            query = q,
                            stageAiName = stageAiName,
                            stageSubtitle = stageSubtitle
                        )
                    }
                )
                _uiState.value = AiResponseUiState.Success(response)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "Unexpected error in keyless AI compatibility lookup for '$q'", e)
                // Even on unexpected runtime exception, gracefully present Stage 4 fuzzy fallback
                val norm = SmartQueryEngine.normalizeQueryForAi(q)
                val fallbackModels = SmartQueryEngine.findFuzzyLocalModels(q, limit = 8)
                _uiState.value = AiResponseUiState.Success(
                    AiCompatibilityResponse(
                        query = q,
                        normalizedQuery = norm.coreQuery.ifBlank { q },
                        respondingAiName = AiResponseRepository.AI_NAME_FUZZY_MATCHER,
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
            }
        }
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
        _searchQuery.value = ""
        _uiState.value = AiResponseUiState.Idle
    }
}
