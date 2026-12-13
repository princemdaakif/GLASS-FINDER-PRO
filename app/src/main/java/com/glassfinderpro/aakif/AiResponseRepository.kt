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
            knownAliases: Collection<String> = emptyList(),
            knownDualNetworkModels: Set<String> = emptySet()
        ): MoldExtractionResult {
            val cleanTarget = targetModel.trim()
            if (cleanTarget.isEmpty()) {
                return MoldExtractionResult(emptyList(), emptyList(), emptyList(), 0, 0)
            }
            val queryKey = ExactModelMatcher.parseKey(cleanTarget)
            if (!queryKey.isValid) {
                return MoldExtractionResult(emptyList(), emptyList(), emptyList(), 0, 0)
            }
            val aliasKeys = knownAliases
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { ExactModelMatcher.parseKey(it) }
                .filter { it.isValid }

            val parsedMeibo = meiboProducts.map { product ->
                product to ExactModelMatcher.extractMeiboGroupModels(product)
            }
            val parsedNeMinute = neMinuteItems.map { item ->
                val groups = if (item.deviceGroups.isNotEmpty()) {
                    item.deviceGroups
                } else if (item.compatibleDevices.isNotEmpty()) {
                    listOf(DeviceGroup(groupName = "General", devices = item.compatibleDevices))
                } else {
                    emptyList()
                }
                item to groups.map { group -> group to ExactModelMatcher.extractNeMinuteGroupModels(group) }
            }

            val detectedDual = ExactModelMatcher.detectDualNetworkModels(
                sequence {
                    for ((_, entries) in parsedMeibo) {
                        for (e in entries) yield(e.key)
                    }
                    for ((_, groupList) in parsedNeMinute) {
                        for ((_, entries) in groupList) {
                            for (e in entries) yield(e.key)
                        }
                    }
                }
            )
            val allDualModels = if (knownDualNetworkModels.isEmpty()) {
                detectedDual
            } else {
                detectedDual + knownDualNetworkModels
            }
            val isDual = queryKey.model in allDualModels || CatalogCorrections.isDualNetworkModel(queryKey)

            fun matchesTargetOrAlias(candKey: ExactModelMatcher.ModelKey): Boolean {
                if (ExactModelMatcher.isExactMatch(candKey, queryKey, modelHasBoth4GAnd5G = isDual)) {
                    return true
                }
                return aliasKeys.any { aliasKey ->
                    val aliasDual = aliasKey.model in allDualModels || CatalogCorrections.isDualNetworkModel(aliasKey)
                    ExactModelMatcher.isExactMatch(candKey, aliasKey, modelHasBoth4GAnd5G = aliasDual)
                }
            }

            data class SiblingSlot(
                val displayLabel: String,
                val key: ExactModelMatcher.ModelKey,
                val sourcesMask: Int,
                val count: Int,
                val order: Int
            )

            var seq = 0
            val byModelBucket = LinkedHashMap<Pair<String, String>, MutableMap<String?, SiblingSlot>>()

            fun recordSiblingEntry(entry: ExactModelMatcher.ParsedModel, sourceBit: Int) {
                val candKey = entry.key
                if (!candKey.isValid) return
                val cleaned = entry.displayName.trim()
                if (cleaned.length < 2) return
                if (SmartQueryEngine.isCatalogNoiseLabel(cleaned)) return

                // Exclude the searched model itself (and its official Known As aliases) from sibling chips
                if (matchesTargetOrAlias(candKey)) return
                // Exclude same-brand sibling variants (e.g., T5x / T5 4G / T5 Pro / T5 Lite when searching T5)
                if (ExactModelMatcher.isSiblingVariantOfQuery(candKey, queryKey, modelHasBoth4GAnd5G = isDual)) return

                val bucket = candKey.model to CatalogSearchIndex.networkBucketFor(candKey, allDualModels)
                val brandMap = byModelBucket.getOrPut(bucket) { LinkedHashMap() }
                val existing = brandMap[candKey.brand]
                if (existing == null) {
                    brandMap[candKey.brand] = SiblingSlot(
                        displayLabel = cleaned,
                        key = candKey,
                        sourcesMask = sourceBit,
                        count = 1,
                        order = seq++
                    )
                } else {
                    brandMap[candKey.brand] = existing.copy(
                        displayLabel = choosePreferredDisplayLabel(existing.displayLabel, cleaned),
                        sourcesMask = existing.sourcesMask or sourceBit,
                        count = existing.count + 1
                    )
                }
            }

            // 1. Strict Card-Level Gate on Meibo Cards (with CatalogCorrections + 4G/5G exactness)
            val acceptedMeibo = ArrayList<ProductItem>()
            for ((product, parsedEntries) in parsedMeibo) {
                val glassCode = ExactModelMatcher.extractMeiboGlassCode(product)
                if (CatalogCorrections.isGroupBlockedForQuery(queryKey, glassCode)) continue

                val isExactCard = parsedEntries.any { entry ->
                    !SmartQueryEngine.isCatalogNoiseLabel(entry.displayName) &&
                        matchesTargetOrAlias(entry.key)
                }
                if (!isExactCard) continue

                val visibleModels = parsedEntries
                    .filter { entry ->
                        entry.displayName.length >= 2 &&
                            !SmartQueryEngine.isCatalogNoiseLabel(entry.displayName) &&
                            !ExactModelMatcher.isSiblingVariantOfQuery(entry.key, queryKey, modelHasBoth4GAnd5G = isDual)
                    }
                    .map { it.displayName }
                    .distinct()

                acceptedMeibo.add(product.copy(mobiles = visibleModels))
                for (entry in parsedEntries) {
                    recordSiblingEntry(entry, sourceBit = 1)
                }
            }

            // 2. Strict Card/Group-Level Gate on NE-Minute Cards (with CatalogCorrections + 4G/5G exactness)
            val acceptedNeMinute = ArrayList<NEMinuteItem>()
            var acceptedNeGroupCount = 0
            for ((item, groupList) in parsedNeMinute) {
                val matchedGroups = ArrayList<DeviceGroup>()
                for ((group, parsedEntries) in groupList) {
                    val glassCode = ExactModelMatcher.extractNeMinuteGlassCode(group)
                    if (CatalogCorrections.isGroupBlockedForQuery(queryKey, glassCode)) continue

                    val isExactGroup = parsedEntries.any { entry ->
                        !SmartQueryEngine.isCatalogNoiseLabel(entry.displayName) &&
                            matchesTargetOrAlias(entry.key)
                    }
                    if (!isExactGroup) continue

                    acceptedNeGroupCount++
                    val visibleDevices = parsedEntries
                        .filter { entry ->
                            entry.displayName.length >= 2 &&
                                !SmartQueryEngine.isCatalogNoiseLabel(entry.displayName) &&
                                !ExactModelMatcher.isSiblingVariantOfQuery(entry.key, queryKey, modelHasBoth4GAnd5G = isDual)
                        }
                        .map { it.displayName }
                        .distinct()

                    matchedGroups.add(group.copy(devices = visibleDevices))
                    for (entry in parsedEntries) {
                        recordSiblingEntry(entry, sourceBit = 2)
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

            // Collapse bare model labels into their branded twin if unambiguously present (e.g. "V80 Lite" -> "Vivo V80 Lite")
            val collapsedSlots = ArrayList<SiblingSlot>(byModelBucket.size)
            for (brandMap in byModelBucket.values) {
                val unbranded = brandMap[null]
                val brandedEntries = brandMap.entries.filter { it.key != null }
                if (unbranded != null && brandedEntries.size == 1) {
                    val onlyBranded = brandedEntries.first().value
                    collapsedSlots.add(
                        onlyBranded.copy(
                            sourcesMask = onlyBranded.sourcesMask or unbranded.sourcesMask,
                            count = onlyBranded.count + unbranded.count,
                            order = minOf(onlyBranded.order, unbranded.order)
                        )
                    )
                } else if (unbranded != null && brandedEntries.size > 1 && queryKey.brand != null) {
                    val targetSlot = brandMap[queryKey.brand]
                    if (targetSlot != null) {
                        for ((bKey, slot) in brandMap) {
                            if (bKey == null) continue
                            if (bKey == queryKey.brand) {
                                collapsedSlots.add(
                                    slot.copy(
                                        sourcesMask = slot.sourcesMask or unbranded.sourcesMask,
                                        count = slot.count + unbranded.count,
                                        order = minOf(slot.order, unbranded.order)
                                    )
                                )
                            } else {
                                collapsedSlots.add(slot)
                            }
                        }
                    } else {
                        collapsedSlots.addAll(brandMap.values)
                    }
                } else {
                    collapsedSlots.addAll(brandMap.values)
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
            val exHasBrand = ExactModelMatcher.parseKey(existing).brand != null
            val candHasBrand = ExactModelMatcher.parseKey(candidate).brand != null
            if (candHasBrand && !exHasBrand) return candidate
            if (exHasBrand && !candHasBrand) return existing
            return if (candidate.length in 3 until existing.length) candidate else existing
        }
    }

    private val appContext = context.applicationContext

    init {
        CatalogCorrections.init(appContext)
    }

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
        val k = ExactModelMatcher.parseKey(query)
        if (k.isValid) {
            return "${k.brand.orEmpty()}|${k.model}|${k.network.name}"
        }
        return SmartQueryEngine.canonicalVariantKey(query)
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
            knownAliases = knownAliases,
            knownDualNetworkModels = catalogIndexRepository.getCurrentIndex().dualNetworkModels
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
            knownAliases = knownAliases,
            knownDualNetworkModels = catalogIndexRepository.getCurrentIndex().dualNetworkModels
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
