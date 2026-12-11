package com.glassfinderpro.aakif

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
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
        val targetAiName: String,
        val targetModelId: String,
        val isFailover: Boolean = false
    ) : AiResponseUiState

    data class Streaming(
        val query: String,
        val respondingAiName: String,
        val respondingModelId: String,
        val partialModels: List<String>,
        val rawText: String,
        val wasFailover: Boolean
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
 * ViewModel for the AI Response tab.
 * Lazily holds AiResponseRepository, preserves coroutine cancellation, and surfaces real AI/network errors.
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

        // Avoid re-querying if we already have a fresh result for the exact same query & preference
        if (!bypassCache) {
            val existing = _uiState.value
            if (existing is AiResponseUiState.Success &&
                existing.response.query.equals(q, ignoreCase = true) &&
                existing.response.respondingModelId == pref.primaryModelId
            ) {
                return
            }
            repository.getCachedResponse(q, pref)?.let { cached ->
                _uiState.value = AiResponseUiState.Success(cached)
                return
            }
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = AiResponseUiState.Loading(
                query = q,
                targetAiName = pref.primaryDisplayName,
                targetModelId = pref.primaryModelId
            )

            try {
                var currentFailover = false
                val response = repository.fetchCompatibilityResponse(
                    phoneModel = q,
                    preference = pref,
                    bypassCache = bypassCache,
                    onAttemptStarted = { aiName, modelId, isFailover ->
                        currentFailover = isFailover
                        _uiState.value = AiResponseUiState.Loading(
                            query = q,
                            targetAiName = aiName,
                            targetModelId = modelId,
                            isFailover = isFailover
                        )
                    },
                    onStreamingChunk = { aiName, modelId, partialText, partialModels ->
                        _uiState.value = AiResponseUiState.Streaming(
                            query = q,
                            respondingAiName = aiName,
                            respondingModelId = modelId,
                            partialModels = partialModels,
                            rawText = partialText,
                            wasFailover = currentFailover
                        )
                    }
                )

                if (response.rawText.isNotBlank()) {
                    _uiState.value = AiResponseUiState.Success(response)
                } else {
                    _uiState.value = AiResponseUiState.Error(
                        query = q,
                        message = "${response.respondingAiName} returned an empty response. Tap Retry or verify in Meibo / NE-Minute."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_VM_TAG, "AI compatibility lookup timed out for '$q'", e)
                _uiState.value = AiResponseUiState.Error(
                    query = q,
                    message = "AI response timed out. Check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "AI compatibility lookup failed for '$q'", e)
                _uiState.value = AiResponseUiState.Error(
                    query = q,
                    message = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Unable to fetch AI compatibility right now. Please try again."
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
