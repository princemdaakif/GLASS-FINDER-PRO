package com.glassfinderpro.aakif

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AiModelPreference(
    val key: String,
    val shortLabel: String,
    val primaryModelId: String,
    val primaryDisplayName: String
) {
    AUTO(
        key = "auto",
        shortLabel = "Auto",
        primaryModelId = "meibo-neminute-merged",
        primaryDisplayName = "Meibo + NE-Minute"
    ),
    FLASH_LITE(
        key = "flash_lite",
        shortLabel = "Fast",
        primaryModelId = "meibo-neminute-merged",
        primaryDisplayName = "Meibo + NE-Minute"
    ),
    FLASH(
        key = "flash",
        shortLabel = "Deep",
        primaryModelId = "meibo-neminute-merged",
        primaryDisplayName = "Meibo + NE-Minute"
    );

    companion object {
        fun fromKey(raw: String?): AiModelPreference =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

@Immutable
data class MatchedPhoneItem(
    val modelKey: String,
    val model: String,
    val brand: String,
    val imageUrl: String = "",
    val displayInches: Double = 0.0,
    val sourceTag: String = "Catalog",
    val isSearched: Boolean = false,
    val isMaster: Boolean = false
)

@Immutable
data class AiCompatibilityResponse(
    val query: String,
    val normalizedQuery: String,
    val respondingAiName: String,
    val respondingModelId: String,
    val matchedModels: List<String>,
    val rawText: String,
    val latencyMs: Long,
    val stageTag: String,
    val specSummary: String? = null,
    val wasTypoCorrected: Boolean = false,
    val isFuzzyFallback: Boolean = false,
    val fromCache: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
    val heroSpec: DeviceSpecEntity? = null,
    val masterModelName: String = "",
    val masterImageUrl: String = "",
    val matchedItems: List<MatchedPhoneItem> = emptyList(),
    val excludedCount: Int = 0,
    val activeSources: List<String> = emptyList(),
    val isExactFitOnly: Boolean = false,
    val exactFitHint: String? = null
)

/**
 * Pure dual-catalog compatibility repository backed strictly by Meibo & NE-Minute.
 * Zero AI calls, zero web scraping fallback, zero display-spec guessing or model expansion.
 */
class AiResponseRepository(context: Context) {

    companion object {
        const val AI_NAME_THREE_SOURCE_FUSION = "Meibo + NE-Minute"
        const val AI_NAME_VERIFIED_TWIN = "Meibo + NE-Minute"
        const val AI_NAME_DUAL_CATALOG = "Meibo + NE-Minute"
        const val AI_NAME_DISPLAY_SPEC = "Meibo + NE-Minute"
        const val AI_NAME_FUZZY_MATCHER = "Meibo + NE-Minute"
        const val AI_NAME_EXACT_FIT = "No match found"
        const val STAGE_EXACT_FIT_ONLY = "NO MATCH"

        fun buildExactFitOnlyHint(modelName: String, spec: DeviceSpecEntity?): String =
            "No match found"
    }

    private val appContext = context.applicationContext
    private val catalogIndexRepository by lazy { CatalogIndexRepository.getInstance(appContext) }
    private val responseCache = object : LruCache<String, AiCompatibilityResponse>(64) {}

    fun getCachedResponse(query: String, preference: AiModelPreference): AiCompatibilityResponse? {
        val key = cacheKey(query)
        return responseCache.get(key)?.copy(fromCache = true)
    }

    fun clearCache() {
        responseCache.evictAll()
    }

    private fun cacheKey(query: String): String {
        val id = BrandNormalization.parseIdentity(CatalogModelCleaner.cleanQueryForLookup(query).ifBlank { query })
        return "${id.brand.orEmpty()}|${id.strippedCompact}"
    }

    private fun formatBulletList(models: List<String>): String =
        models.joinToString("\n") { "- $it" }

    suspend fun fetchCompatibilityResponse(
        phoneModel: String,
        preference: AiModelPreference = AiModelPreference.AUTO,
        bypassCache: Boolean = false,
        preferredGsmArenaUrl: String? = null,
        onStageChanged: (stageAiName: String, stageSubtitle: String) -> Unit = { _, _ -> }
    ): AiCompatibilityResponse = withContext(Dispatchers.Default) {
        val rawInput = phoneModel.trim()
        val key = cacheKey(rawInput)

        if (!bypassCache && key != "|") {
            responseCache.get(key)?.let { cached ->
                return@withContext cached.copy(fromCache = true)
            }
        }

        val startMs = System.currentTimeMillis()
        onStageChanged("Compatible Models", "Searching local Meibo & NE-Minute catalogs for \"$rawInput\"...")

        val outcome = catalogIndexRepository.searchLocalInstantOrFetch(
            query = rawInput,
            meiboCategoryId = "",
            forceRefresh = bypassCache
        )

        val response = buildResponseFromOutcome(rawInput, outcome, startMs)
        if (response.matchedModels.isNotEmpty() && key != "|") {
            responseCache.put(key, response)
        }
        response
    }

    suspend fun synthesizeFromCatalogs(
        phoneModel: String,
        preference: AiModelPreference = AiModelPreference.AUTO,
        meiboProducts: List<ProductItem>,
        neMinuteItems: List<NEMinuteItem>,
        existingHeroSpec: DeviceSpecEntity? = null
    ): AiCompatibilityResponse = withContext(Dispatchers.Default) {
        val startMs = System.currentTimeMillis()
        val rawInput = phoneModel.trim()
        val outcome = CatalogSearchIndex.build(meiboProducts, neMinuteItems).search(rawInput)
        buildResponseFromOutcome(rawInput, outcome, startMs, existingHeroSpec)
    }

    internal fun buildResponseFromOutcome(
        rawInput: String,
        outcome: CatalogSearchOutcome,
        startMs: Long = System.currentTimeMillis(),
        existingHeroSpec: DeviceSpecEntity? = null
    ): AiCompatibilityResponse {
        val cleanDisplay = CatalogModelCleaner.cleanQueryForLookup(rawInput).ifBlank { rawInput }
        val matched = outcome.matchedModels
        val sources = buildList {
            if (outcome.fromMeiboCount > 0) add("Meibo")
            if (outcome.fromNeMinuteCount > 0) add("NE-Minute")
        }
        val sourceSubtitle = when {
            outcome.fromMeiboCount > 0 && outcome.fromNeMinuteCount > 0 -> "Meibo + NE-Minute"
            outcome.fromMeiboCount > 0 -> "Meibo"
            outcome.fromNeMinuteCount > 0 -> "NE-Minute"
            else -> "Meibo + NE-Minute"
        }
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(outcome.latencyMs.coerceAtLeast(1L))
        val items = matched.map { modelName ->
            val id = BrandNormalization.parseIdentity(modelName)
            MatchedPhoneItem(
                modelKey = id.fullCompact.ifBlank { modelName.lowercase(Locale.ROOT) },
                model = modelName,
                brand = BrandNormalization.formatBrandDisplay(id),
                sourceTag = sourceSubtitle,
                isSearched = BrandNormalization.isExactMatch(
                    BrandNormalization.parseIdentity(cleanDisplay),
                    id
                )
            )
        }

        return AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = cleanDisplay,
            respondingAiName = sourceSubtitle,
            respondingModelId = "meibo-neminute-index",
            matchedModels = matched,
            rawText = if (matched.isNotEmpty()) formatBulletList(matched) else "",
            latencyMs = latency,
            stageTag = if (sources.isNotEmpty()) sources.joinToString(" + ") else "NO MATCH",
            specSummary = null,
            wasTypoCorrected = false,
            isFuzzyFallback = false,
            fromCache = false,
            heroSpec = existingHeroSpec,
            masterModelName = cleanDisplay,
            matchedItems = items,
            activeSources = sources,
            isExactFitOnly = matched.isEmpty(),
            exactFitHint = if (matched.isEmpty()) "No match found" else null
        )
    }
}
