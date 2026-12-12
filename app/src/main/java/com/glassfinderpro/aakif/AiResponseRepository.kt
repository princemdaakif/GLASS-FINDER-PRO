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
 * Enforces card-level exact variant isolation via [SmartQueryEngine.matchesExactModelVariant]:
 * searching a base model like `T5` extracts sibling models ONLY from cards containing exact
 * `T5` / `VIVO T5` (or official GSMArena `Known as` aliases) and completely rejects sibling
 * variant cards (`T5X`, `T5 PRO`, `T5 LITE`).
 */
class AiResponseRepository(context: Context) {

    internal data class MoldExtractionResult(
        val siblingModels: List<String>,
        val acceptedMeiboProducts: List<ProductItem>,
        val acceptedNeMinuteItems: List<NEMinuteItem>,
        val acceptedMeiboCardCount: Int,
        val acceptedNeMinuteCardCount: Int
    )

    companion object {
        const val AI_NAME_THREE_SOURCE_FUSION = "Meibo + NE-Minute"
        const val AI_NAME_VERIFIED_TWIN = "Meibo + NE-Minute"
        const val AI_NAME_DUAL_CATALOG = "Meibo + NE-Minute"
        const val AI_NAME_DISPLAY_SPEC = "Meibo + NE-Minute"
        const val AI_NAME_FUZZY_MATCHER = "Meibo + NE-Minute"
        const val AI_NAME_EXACT_FIT = "No exact match found"
        const val STAGE_EXACT_FIT_ONLY = "NO MATCH"

        fun buildExactFitOnlyHint(modelName: String, spec: DeviceSpecEntity?): String =
            "No exact match found"

        /**
         * Strict card-level exact-variant mold extractor (pure Kotlin, zero Android dependencies):
         * 1. Inspects every model inside each Meibo card (`ProductItem`) and NE-Minute group
         *    (`NEMinuteItem.deviceGroups` / `compatibleDevices`).
         * 2. Accepts a card/group IF AND ONLY IF at least one model inside it satisfies
         *    [SmartQueryEngine.matchesExactModelVariant] against [targetModel] or [knownAliases].
         *    Cards containing only `T5X`, `VIVO T5X`, `T5 PRO`, `T5 LITE`, etc. are rejected.
         * 3. Extracts sibling models from accepted cards, translates Chinese brand prefixes
         *    (`荣耀` -> `Honor`, `小米` -> `Xiaomi`, `红米` -> `Redmi`), filters non-device catalog
         *    noise (`One Minute`, `300C`, `BDL`, `AG Glass`, `HD Glass`, `Privacy`, mold codes
         *    like `F-vi04` / `W-V15`), excludes the searched model itself and same-brand sibling
         *    variants, and deduplicates case-insensitively.
         */
        internal fun extractExactMoldSiblings(
            targetModel: String,
            meiboProducts: List<ProductItem>,
            neMinuteItems: List<NEMinuteItem>,
            knownAliases: Collection<String> = emptyList()
        ): MoldExtractionResult {
            val cleanTarget = targetModel.trim()
            if (cleanTarget.isEmpty()) {
                return MoldExtractionResult(emptyList(), emptyList(), emptyList(), 0, 0)
            }
            val queryKey = ExactModelMatcher.parseKey(cleanTarget)
            val cleanAliases = knownAliases.map { it.trim() }.filter { it.isNotEmpty() }

            data class SiblingSlot(
                val displayLabel: String,
                val sourcesMask: Int,
                val count: Int,
                val order: Int
            )

            var seq = 0
            val siblingMap = LinkedHashMap<String, SiblingSlot>()

            fun formatCleanLabel(rawLabel: String): String {
                val translated = SmartQueryEngine.normalizeCanonicalChipLabel(rawLabel)
                val base = translated.ifBlank { rawLabel.trim() }
                return base.replace(Regex("""\s+"""), " ").trim()
            }

            fun recordSiblingCandidate(rawCandidate: String, sourceBit: Int) {
                val cleaned = formatCleanLabel(rawCandidate)
                if (cleaned.length < 2) return
                if (SmartQueryEngine.isCatalogNoiseLabel(cleaned)) return

                // Exclude the searched model itself (and its official Known As aliases) from sibling chips
                if (SmartQueryEngine.matchesExactModelVariant(cleaned, cleanTarget, cleanAliases)) {
                    return
                }
                // Exclude same-brand sibling variants (e.g., T5x / T5 Pro / T5 Lite when searching T5)
                val candKey = ExactModelMatcher.parseKey(cleaned)
                if (!candKey.isValid) return
                if (ExactModelMatcher.isSiblingVariantOfQuery(candKey, queryKey)) return
                if (SmartQueryEngine.hasSeriesVariantConflict(cleanTarget, cleaned)) return

                val dedupKey = SmartQueryEngine.canonicalVariantKey(cleaned).lowercase(Locale.ROOT)
                if (dedupKey.length < 2) return

                val existing = siblingMap[dedupKey]
                if (existing == null) {
                    siblingMap[dedupKey] = SiblingSlot(
                        displayLabel = cleaned,
                        sourcesMask = sourceBit,
                        count = 1,
                        order = seq++
                    )
                } else {
                    val preferred = choosePreferredDisplayLabel(existing.displayLabel, cleaned)
                    siblingMap[dedupKey] = existing.copy(
                        displayLabel = preferred,
                        sourcesMask = existing.sourcesMask or sourceBit,
                        count = existing.count + 1
                    )
                }
            }

            // 1. Strict Card-Level Gate on Meibo Cards
            val acceptedMeibo = ArrayList<ProductItem>()
            for (product in meiboProducts) {
                val parsedEntries = ExactModelMatcher.extractMeiboGroupModels(product)
                val cardCandidates = if (parsedEntries.isNotEmpty()) {
                    parsedEntries.map { it.displayName }
                } else {
                    product.mobiles
                }
                val isExactCard = cardCandidates.any { cand ->
                    !SmartQueryEngine.isCatalogNoiseLabel(cand) &&
                        SmartQueryEngine.matchesExactModelVariant(cand, cleanTarget, cleanAliases)
                }
                if (!isExactCard) continue

                val visibleModels = cardCandidates
                    .map(::formatCleanLabel)
                    .filter { cand ->
                        cand.length >= 2 &&
                            !SmartQueryEngine.isCatalogNoiseLabel(cand) &&
                            !ExactModelMatcher.isSiblingVariantOfQuery(ExactModelMatcher.parseKey(cand), queryKey)
                    }
                    .distinctBy { SmartQueryEngine.canonicalVariantKey(it).lowercase(Locale.ROOT) }

                acceptedMeibo.add(product.copy(mobiles = visibleModels))
                for (cand in cardCandidates) {
                    recordSiblingCandidate(cand, sourceBit = 1)
                }
            }

            // 2. Strict Card/Group-Level Gate on NE-Minute Cards
            val acceptedNeMinute = ArrayList<NEMinuteItem>()
            var acceptedNeGroupCount = 0
            for (item in neMinuteItems) {
                val groups = if (item.deviceGroups.isNotEmpty()) {
                    item.deviceGroups
                } else if (item.compatibleDevices.isNotEmpty()) {
                    listOf(DeviceGroup(groupName = "General", devices = item.compatibleDevices))
                } else {
                    emptyList()
                }

                val matchedGroups = ArrayList<DeviceGroup>()
                for (group in groups) {
                    val parsedEntries = ExactModelMatcher.extractNeMinuteGroupModels(group)
                    val groupCandidates = if (parsedEntries.isNotEmpty()) {
                        parsedEntries.map { it.displayName }
                    } else {
                        group.devices
                    }
                    val isExactGroup = groupCandidates.any { cand ->
                        !SmartQueryEngine.isCatalogNoiseLabel(cand) &&
                            SmartQueryEngine.matchesExactModelVariant(cand, cleanTarget, cleanAliases)
                    }
                    if (!isExactGroup) continue

                    acceptedNeGroupCount++
                    val visibleDevices = groupCandidates
                        .map(::formatCleanLabel)
                        .filter { cand ->
                            cand.length >= 2 &&
                                !SmartQueryEngine.isCatalogNoiseLabel(cand) &&
                                !ExactModelMatcher.isSiblingVariantOfQuery(ExactModelMatcher.parseKey(cand), queryKey)
                        }
                        .distinctBy { SmartQueryEngine.canonicalVariantKey(it).lowercase(Locale.ROOT) }

                    matchedGroups.add(group.copy(devices = visibleDevices))
                    for (cand in groupCandidates) {
                        recordSiblingCandidate(cand, sourceBit = 2)
                    }
                }

                if (matchedGroups.isNotEmpty()) {
                    acceptedNeMinute.add(
                        item.copy(
                            deviceGroups = matchedGroups,
                            compatibleDevices = matchedGroups.flatMap { it.devices }.distinct()
                        )
                    )
                }
            }

            // Collapse bare model labels into their branded twin if unambiguously present (e.g. "A6" -> "OPPO A6")
            val byNoBrand = LinkedHashMap<String, MutableList<Pair<String, SiblingSlot>>>()
            for ((k, slot) in siblingMap) {
                val noBrand = SmartQueryEngine.canonicalVariantKeyNoBrand(slot.displayLabel).lowercase(Locale.ROOT)
                byNoBrand.getOrPut(noBrand) { ArrayList() }.add(k to slot)
            }
            val collapsedSlots = ArrayList<SiblingSlot>(siblingMap.size)
            for (entries in byNoBrand.values) {
                if (entries.size == 1) {
                    collapsedSlots.add(entries[0].second)
                } else {
                    val branded = entries.filter { GsmArenaRepository.extractBrandFromModel(it.second.displayLabel).isNotBlank() }
                    val unbranded = entries.filter { GsmArenaRepository.extractBrandFromModel(it.second.displayLabel).isBlank() }
                    if (branded.size == 1 && unbranded.isNotEmpty()) {
                        val b = branded[0].second
                        val mergedMask = unbranded.fold(b.sourcesMask) { acc, item -> acc or item.second.sourcesMask }
                        val mergedCount = unbranded.fold(b.count) { acc, item -> acc + item.second.count }
                        val minOrder = minOf(b.order, unbranded.minOf { it.second.order })
                        collapsedSlots.add(b.copy(sourcesMask = mergedMask, count = mergedCount, order = minOrder))
                    } else {
                        entries.forEach { collapsedSlots.add(it.second) }
                    }
                }
            }

            val orderedSiblings = collapsedSlots
                .sortedWith(
                    compareByDescending<SiblingSlot> { if (it.sourcesMask == 3) 1 else 0 }
                        .thenByDescending { it.count }
                        .thenBy { it.order }
                )
                .map { it.displayLabel }

            return MoldExtractionResult(
                siblingModels = orderedSiblings,
                acceptedMeiboProducts = acceptedMeibo,
                acceptedNeMinuteItems = acceptedNeMinute,
                acceptedMeiboCardCount = acceptedMeibo.size,
                acceptedNeMinuteCardCount = acceptedNeGroupCount
            )
        }

        private fun choosePreferredDisplayLabel(existing: String, candidate: String): String {
            val exHasBrand = GsmArenaRepository.extractBrandFromModel(existing).isNotBlank()
            val candHasBrand = GsmArenaRepository.extractBrandFromModel(candidate).isNotBlank()
            if (candHasBrand && !exHasBrand) return candidate
            if (exHasBrand && !candHasBrand) return existing
            return if (candidate.length in 3 until existing.length) candidate else existing
        }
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
        val canonical = SmartQueryEngine.canonicalVariantKey(query)
        if (canonical.isNotEmpty()) return canonical
        val k = ExactModelMatcher.parseKey(query)
        return "${k.brand.orEmpty()}|${k.model}"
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

        if (!bypassCache && key.isNotEmpty() && key != "|") {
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
        if (response.matchedModels.isNotEmpty() && key.isNotEmpty() && key != "|") {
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
        val knownAliases = existingHeroSpec?.knownAsList().orEmpty()
        val extracted = extractExactMoldSiblings(
            targetModel = rawInput,
            meiboProducts = meiboProducts,
            neMinuteItems = neMinuteItems,
            knownAliases = knownAliases
        )
        buildResponseFromExtraction(
            rawInput = rawInput,
            extracted = extracted,
            startMs = startMs,
            fallbackLatencyMs = 1L,
            existingHeroSpec = existingHeroSpec
        )
    }

    internal fun buildResponseFromOutcome(
        rawInput: String,
        outcome: CatalogSearchOutcome,
        startMs: Long = System.currentTimeMillis(),
        existingHeroSpec: DeviceSpecEntity? = null
    ): AiCompatibilityResponse {
        val knownAliases = existingHeroSpec?.knownAsList().orEmpty()
        val extracted = extractExactMoldSiblings(
            targetModel = rawInput,
            meiboProducts = outcome.meiboProducts,
            neMinuteItems = outcome.neMinuteItems,
            knownAliases = knownAliases
        )
        return buildResponseFromExtraction(
            rawInput = rawInput,
            extracted = extracted,
            startMs = startMs,
            fallbackLatencyMs = outcome.latencyMs,
            existingHeroSpec = existingHeroSpec
        )
    }

    private fun buildResponseFromExtraction(
        rawInput: String,
        extracted: MoldExtractionResult,
        startMs: Long,
        fallbackLatencyMs: Long,
        existingHeroSpec: DeviceSpecEntity?
    ): AiCompatibilityResponse {
        val cleanDisplay = rawInput.trim()
        val matched = extracted.siblingModels
        val hasMatchedCatalogMold = extracted.acceptedMeiboCardCount > 0 || extracted.acceptedNeMinuteCardCount > 0

        val sources = buildList {
            if (extracted.acceptedMeiboCardCount > 0) add("Meibo")
            if (extracted.acceptedNeMinuteCardCount > 0) add("NE-Minute")
        }
        val sourceSubtitle = when {
            extracted.acceptedMeiboCardCount > 0 && extracted.acceptedNeMinuteCardCount > 0 -> "Meibo + NE-Minute"
            extracted.acceptedMeiboCardCount > 0 -> "Meibo"
            extracted.acceptedNeMinuteCardCount > 0 -> "NE-Minute"
            else -> "Meibo + NE-Minute"
        }
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(fallbackLatencyMs.coerceAtLeast(1L))
        val items = matched.map { modelName ->
            val k = ExactModelMatcher.parseKey(modelName)
            MatchedPhoneItem(
                modelKey = "${k.brand.orEmpty()}|${k.model}",
                model = modelName,
                brand = ExactModelMatcher.formatBrandDisplay(k.brand)
                    .ifBlank { GsmArenaRepository.extractBrandFromModel(modelName) },
                sourceTag = sourceSubtitle,
                isSearched = false
            )
        }

        val exactFitHint = when {
            matched.isNotEmpty() -> null
            hasMatchedCatalogMold -> "Exact mold found for \"$cleanDisplay\" — no other sibling models share this glass"
            else -> "No exact match found"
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
            masterModelName = existingHeroSpec?.model?.takeIf { it.isNotBlank() } ?: cleanDisplay,
            masterImageUrl = existingHeroSpec?.imageUrl.orEmpty(),
            matchedItems = items,
            activeSources = sources,
            isExactFitOnly = matched.isEmpty(),
            exactFitHint = exactFitHint
        )
    }
}
