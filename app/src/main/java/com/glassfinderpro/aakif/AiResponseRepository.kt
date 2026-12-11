package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val AI_REPO_TAG = "AiResponseRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("""\b(?:429|503|504)\b""")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("""\b(?:400|401|403)\b""")
private val BULLET_PREFIX_REGEX = Regex("""^\s*(?:[-*•▪▸►]+|\d+[.)])\s*""")
private val MARKDOWN_BOLD_REGEX = Regex("""[*_`]+""")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

enum class AiModelPreference(
    val key: String,
    val shortLabel: String,
    val primaryModelId: String,
    val primaryDisplayName: String
) {
    AUTO(
        key = "auto",
        shortLabel = "Auto",
        primaryModelId = "gemini-4-hydrogen",
        primaryDisplayName = "Gemini 4 Hydrogen"
    ),
    FLASH_LITE(
        key = "flash_lite",
        shortLabel = "Fast",
        primaryModelId = "gemini-3.5-flash-lite",
        primaryDisplayName = "Gemini 3.5 Flash-Lite"
    ),
    FLASH(
        key = "flash",
        shortLabel = "Balanced",
        primaryModelId = "gemini-3.8-flash",
        primaryDisplayName = "Gemini 3.8 Flash"
    );

    companion object {
        fun fromKey(raw: String?): AiModelPreference =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

@Immutable
data class AiCompatibilityResponse(
    val query: String,
    val respondingAiName: String,
    val respondingModelId: String,
    val matchedModels: List<String>,
    val rawText: String,
    val latencyMs: Long,
    val wasFailover: Boolean,
    val fromCache: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

private data class ModelSpec(
    val modelId: String,
    val displayName: String,
    val model: GenerativeModel
)

/**
 * Repository powering the Glass Finder AI Response tab via Firebase AI Logic.
 * - Lazily initializes supported Gemini models with explicit ThinkingLevel configs.
 * - Sends the exact tempered glass compatibility prompt.
 * - Tracks and returns the exact responding AI name & model ID (including failovers).
 */
class AiResponseRepository(context: Context) {

    private val appContext = context.applicationContext
    private val responseCache = object : LruCache<String, AiCompatibilityResponse>(48) {}

    private fun isFirebaseConfigured(): Boolean {
        return try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            FirebaseApp.getApps(appContext).isNotEmpty()
        } catch (e: Throwable) {
            Log.w(AI_REPO_TAG, "FirebaseApp check failed: ${e.message}")
            false
        }
    }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.1f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    // Lazy initialization ensures zero Firebase evaluation at cold start.
    private val hydrogenModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL fails with HTTP 400).
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val flashLiteModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val flashModel by lazy {
        // gemini-3.8-flash requires ThinkingLevel.LOW (MINIMAL fails with HTTP 400).
        buildModel("gemini-3.8-flash", ThinkingLevel.LOW)
    }

    private fun primarySpecFor(preference: AiModelPreference): ModelSpec = when (preference) {
        AiModelPreference.AUTO -> ModelSpec(
            modelId = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            model = hydrogenModel
        )
        AiModelPreference.FLASH_LITE -> ModelSpec(
            modelId = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            model = flashLiteModel
        )
        AiModelPreference.FLASH -> ModelSpec(
            modelId = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash",
            model = flashModel
        )
    }

    private fun fallbackSpec(): ModelSpec = ModelSpec(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        model = flashLiteModel
    )

    fun buildPrompt(phoneModel: String): String =
        "Find exact tempered glass matching phone models for: $phoneModel\n\n" +
            "Show only confirmed matching models in a bullet list. No explanations or extra text. Never guess."

    fun getCachedResponse(query: String, preference: AiModelPreference): AiCompatibilityResponse? {
        val key = cacheKey(query, preference)
        return responseCache.get(key)?.copy(fromCache = true)
    }

    fun clearCache() {
        responseCache.evictAll()
    }

    private fun cacheKey(query: String, preference: AiModelPreference): String =
        "${preference.key}|${SmartQueryEngine.normalizeAlphanumeric(query)}"

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    /**
     * Parses bullet-list AI output into a deduplicated, clean list of confirmed phone models.
     */
    fun parseConfirmedModels(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        val result = ArrayList<String>()

        rawText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach

            // Strip markdown bullets / numbering and emphasis characters
            val cleaned = trimmed
                .replace(BULLET_PREFIX_REGEX, "")
                .replace(MARKDOWN_BOLD_REGEX, "")
                .trim()
                .trimEnd('.', ';', ',')

            if (cleaned.length < 2) return@forEach

            // Ignore generic conversational refusal/empty lines rather than showing them as phone models
            val lower = cleaned.lowercase()
            val isMetaSentence = lower.startsWith("no confirmed") ||
                lower.startsWith("none found") ||
                lower.startsWith("sorry") ||
                lower.startsWith("i cannot") ||
                lower.startsWith("i couldn't") ||
                lower.startsWith("unable to") ||
                lower.startsWith("note:") ||
                lower.startsWith("here are") ||
                lower == "none" ||
                lower == "n/a"

            if (!isMetaSentence) {
                val normKey = SmartQueryEngine.normalizeAlphanumeric(cleaned)
                if (normKey.isNotEmpty() && seen.add(normKey)) {
                    result.add(cleaned)
                }
            }
        }
        return result
    }

    /**
     * Queries Firebase AI Logic with streaming chunks, split-timeout failover, and exact responding AI tracking.
     */
    suspend fun fetchCompatibilityResponse(
        phoneModel: String,
        preference: AiModelPreference,
        bypassCache: Boolean = false,
        onAttemptStarted: (aiName: String, modelId: String, isFailover: Boolean) -> Unit = { _, _, _ -> },
        onStreamingChunk: (aiName: String, modelId: String, partialText: String, partialModels: List<String>) -> Unit = { _, _, _, _ -> }
    ): AiCompatibilityResponse = withContext(Dispatchers.IO) {
        val cleanQuery = phoneModel.trim()
        val key = cacheKey(cleanQuery, preference)

        if (!bypassCache) {
            responseCache.get(key)?.let { cached ->
                return@withContext cached.copy(fromCache = true)
            }
        }

        // Crash-proof fallback ONLY when this APK was built without google-services.json
        if (!isFirebaseConfigured()) {
            val startOfflineMs = System.currentTimeMillis()
            val offlineAliases = SmartQueryEngine.getAliasSuggestions(cleanQuery)
            val latency = (System.currentTimeMillis() - startOfflineMs).coerceAtLeast(1L)
            if (offlineAliases.isNotEmpty()) {
                val raw = offlineAliases.joinToString("\n") { "- $it" }
                return@withContext AiCompatibilityResponse(
                    query = cleanQuery,
                    respondingAiName = "Offline Alias Engine",
                    respondingModelId = "model_aliases.json",
                    matchedModels = offlineAliases,
                    rawText = raw,
                    latencyMs = latency,
                    wasFailover = true,
                    fromCache = false
                )
            }
            throw IllegalStateException(
                "Firebase AI is not configured in this build (google-services.json missing) and no offline alias match was found for \"$cleanQuery\"."
            )
        }

        val prompt = buildPrompt(cleanQuery)
        val primary = primarySpecFor(preference)
        val startMs = System.currentTimeMillis()

        suspend fun executeStream(spec: ModelSpec, isFailover: Boolean): AiCompatibilityResponse {
            onAttemptStarted(spec.displayName, spec.modelId, isFailover)
            val buffer = StringBuilder()
            spec.model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val currentText = buffer.toString()
                    onStreamingChunk(
                        spec.displayName,
                        spec.modelId,
                        currentText,
                        parseConfirmedModels(currentText)
                    )
                }
            }
            val finalText = buffer.toString().trim()
            val parsedModels = parseConfirmedModels(finalText)
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            return AiCompatibilityResponse(
                query = cleanQuery,
                respondingAiName = spec.displayName,
                respondingModelId = spec.modelId,
                matchedModels = parsedModels,
                rawText = finalText,
                latencyMs = latency,
                wasFailover = isFailover,
                fromCache = false
            )
        }

        val finalResponse = if (primary.modelId == "gemini-3.5-flash-lite") {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeStream(primary, isFailover = false)
            }
        } else {
            var shouldFallback = false
            try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    executeStream(primary, isFailover = false)
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(AI_REPO_TAG, "Primary model (${primary.modelId}) timed out; failing over to Flash-Lite", e)
                shouldFallback = true
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) {
                    throw e
                }
                Log.w(AI_REPO_TAG, "Primary model (${primary.modelId}) hit transient error; failing over to Flash-Lite", e)
                shouldFallback = true
                null
            } ?: run {
                check(shouldFallback)
                val fallback = fallbackSpec()
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    executeStream(fallback, isFailover = true)
                }
            }
        }

        if (finalResponse.rawText.isNotBlank()) {
            responseCache.put(key, finalResponse)
        }
        finalResponse
    }
}
