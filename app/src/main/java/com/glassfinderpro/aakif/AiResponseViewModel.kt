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

private const val AI_VM_TAG = "CompatibleModelsVM"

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
 * ViewModel exposing compatible tempered-glass model lists strictly from Meibo & NE-Minute.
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

    fun updateInputText(text: String) {
        val trimmed = text.trim()
        if (!trimmed.equals(_searchQuery.value, ignoreCase = true)) {
            activeJob?.cancel()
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

        if (!bypassCache) {
            repository.getCachedResponse(q, pref)?.let { cached ->
                activeJob?.cancel()
                _uiState.value = AiResponseUiState.Success(cached)
                return
            }
        }

        val safeHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
            Log.e(AI_VM_TAG, "Unhandled lookup error for '$q'", throwable)
            _uiState.value = AiResponseUiState.Error(
                query = q,
                message = "Could not complete lookup. Please try again."
            )
        }
        activeJob?.cancel()
        activeJob = viewModelScope.launch(safeHandler) {
            _uiState.value = AiResponseUiState.Loading(
                query = q,
                stageAiName = "Compatible Models",
                stageSubtitle = "Searching Meibo & NE-Minute catalogs for \"$q\"..."
            )

            try {
                val response = repository.fetchCompatibilityResponse(
                    phoneModel = q,
                    preference = pref,
                    bypassCache = bypassCache,
                    preferredGsmArenaUrl = preferredGsmArenaUrl
                )
                _uiState.value = AiResponseUiState.Success(response)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "Unexpected catalog compatibility lookup error for '$q'", e)
                _uiState.value = AiResponseUiState.Success(
                    AiCompatibilityResponse(
                        query = q,
                        normalizedQuery = q,
                        respondingAiName = "Meibo + NE-Minute",
                        respondingModelId = "meibo-neminute-index",
                        matchedModels = emptyList(),
                        rawText = "",
                        latencyMs = 1L,
                        stageTag = "NO MATCH",
                        wasTypoCorrected = false,
                        isFuzzyFallback = false,
                        fromCache = false,
                        masterModelName = q,
                        isExactFitOnly = true,
                        exactFitHint = "No exact match found"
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
