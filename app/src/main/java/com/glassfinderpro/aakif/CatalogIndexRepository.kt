package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

private const val CATALOG_INDEX_TAG = "CatalogIndexRepo"

internal data class IndexedModelEntry(
    val displayLabel: String,
    val identity: BrandNormalization.ModelIdentity
)

internal data class IndexedMeiboMold(
    val product: ProductItem,
    val entries: List<IndexedModelEntry>
)

internal data class IndexedNeMinuteMold(
    val itemIndex: Int,
    val item: NEMinuteItem,
    val group: DeviceGroup,
    val entries: List<IndexedModelEntry>
)

internal data class CatalogSearchOutcome(
    val query: String,
    val matchedModels: List<String>,
    val meiboProducts: List<ProductItem>,
    val neMinuteItems: List<NEMinuteItem>,
    val fromMeiboCount: Int,
    val fromNeMinuteCount: Int,
    val latencyMs: Long,
    val hasCatalogData: Boolean
)

/**
 * Immutable pre-normalized index of BOTH full catalogs (Meibo + NE-Minute).
 * Constructed ONCE off the main thread on Dispatchers.Default so every user search
 * resolves in O(1) hash lookups with zero per-search string cleaning or regex scanning.
 */
internal class CatalogSearchIndex private constructor(
    val meiboProducts: List<ProductItem>,
    val neMinuteItems: List<NEMinuteItem>,
    val allCleanLabels: Set<String>,
    private val meiboByFullKey: Map<String, List<IndexedMeiboMold>>,
    private val meiboBySubBrandKey: Map<String, List<IndexedMeiboMold>>,
    private val meiboByStrippedKey: Map<String, List<IndexedMeiboMold>>,
    private val neMinuteByFullKey: Map<String, List<IndexedNeMinuteMold>>,
    private val neMinuteBySubBrandKey: Map<String, List<IndexedNeMinuteMold>>,
    private val neMinuteByStrippedKey: Map<String, List<IndexedNeMinuteMold>>
) {
    val isEmpty: Boolean
        get() = meiboProducts.isEmpty() && neMinuteItems.isEmpty()

    fun filterMeiboByCategory(categoryId: String): List<ProductItem> {
        if (categoryId.isBlank()) return meiboProducts
        return meiboProducts.filter { it.categoryId == categoryId }
    }

    /**
     * Searches the pre-built index in O(1) for the exact model (ignoring case, spaces,
     * and brand prefixes while preserving variants like V80 / V80 FE / V80 Lite).
     * Never adds, guesses, or expands models outside matched Meibo and NE-Minute molds.
     */
    fun search(rawQuery: String, meiboCategoryId: String = ""): CatalogSearchOutcome {
        val startNs = System.nanoTime()
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            val catItems = if (meiboCategoryId.isNotEmpty()) {
                filterMeiboByCategory(meiboCategoryId)
            } else {
                emptyList()
            }
            return CatalogSearchOutcome(
                query = "",
                matchedModels = emptyList(),
                meiboProducts = catItems,
                neMinuteItems = emptyList(),
                fromMeiboCount = catItems.size,
                fromNeMinuteCount = 0,
                latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L),
                hasCatalogData = !isEmpty
            )
        }

        val qCleaned = CatalogModelCleaner.cleanQueryForLookup(trimmed).ifBlank { trimmed }
        val qId = BrandNormalization.parseIdentity(qCleaned)
        val qNoNetwork = CatalogModelCleaner.stripNetworkAndFillerOnly(qCleaned)
        val qAltId = if (!qNoNetwork.equals(qCleaned, ignoreCase = true) && qNoNetwork.length >= 2) {
            BrandNormalization.parseIdentity(qNoNetwork)
        } else {
            null
        }

        val matchedMeiboMolds = findMatchingMeiboMolds(qId)
            .ifEmpty { if (qAltId != null) findMatchingMeiboMolds(qAltId) else emptyList() }
        val matchedNeMinuteMolds = findMatchingNeMinuteMolds(qId)
            .ifEmpty { if (qAltId != null) findMatchingNeMinuteMolds(qAltId) else emptyList() }

        val mergedModels = mergeAndDeduplicateModels(
            queryId = qId,
            meiboMolds = matchedMeiboMolds,
            neMinuteMolds = matchedNeMinuteMolds
        )

        val meiboTabProducts = if (meiboCategoryId.isNotBlank()) {
            matchedMeiboMolds.map { it.product }.filter { it.categoryId == meiboCategoryId }
        } else {
            matchedMeiboMolds.map { it.product }
        }

        val neMinuteTabItems = buildMatchedNeMinuteItems(matchedNeMinuteMolds)
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)

        return CatalogSearchOutcome(
            query = trimmed,
            matchedModels = mergedModels,
            meiboProducts = meiboTabProducts,
            neMinuteItems = neMinuteTabItems,
            fromMeiboCount = matchedMeiboMolds.size,
            fromNeMinuteCount = matchedNeMinuteMolds.size,
            latencyMs = elapsedMs,
            hasCatalogData = !isEmpty
        )
    }

    private fun findMatchingMeiboMolds(qId: BrandNormalization.ModelIdentity): List<IndexedMeiboMold> {
        if (qId.fullCompact.isEmpty()) return emptyList()
        val candidates = LinkedHashSet<IndexedMeiboMold>()
        meiboByFullKey[qId.fullCompact]?.let(candidates::addAll)
        meiboBySubBrandKey[qId.subBrandCompact]?.let(candidates::addAll)
        meiboByStrippedKey[qId.strippedCompact]?.let(candidates::addAll)
        if (candidates.isEmpty()) return emptyList()

        return candidates.filter { mold ->
            mold.entries.any { BrandNormalization.isExactMatch(qId, it.identity) }
        }
    }

    private fun findMatchingNeMinuteMolds(qId: BrandNormalization.ModelIdentity): List<IndexedNeMinuteMold> {
        if (qId.fullCompact.isEmpty()) return emptyList()
        val candidates = LinkedHashSet<IndexedNeMinuteMold>()
        neMinuteByFullKey[qId.fullCompact]?.let(candidates::addAll)
        neMinuteBySubBrandKey[qId.subBrandCompact]?.let(candidates::addAll)
        neMinuteByStrippedKey[qId.strippedCompact]?.let(candidates::addAll)
        if (candidates.isEmpty()) return emptyList()

        return candidates.filter { mold ->
            mold.entries.any { BrandNormalization.isExactMatch(qId, it.identity) }
        }
    }

    private fun buildMatchedNeMinuteItems(molds: List<IndexedNeMinuteMold>): List<NEMinuteItem> {
        if (molds.isEmpty()) return emptyList()
        val groupedByItem = LinkedHashMap<Int, Pair<NEMinuteItem, MutableList<DeviceGroup>>>()
        for (mold in molds) {
            val pair = groupedByItem.getOrPut(mold.itemIndex) {
                mold.item to ArrayList()
            }
            if (pair.second.none { it === mold.group }) {
                pair.second.add(mold.group)
            }
        }
        return groupedByItem.values.map { (item, matchedGroups) ->
            item.copy(
                deviceGroups = matchedGroups,
                compatibleDevices = matchedGroups.flatMap { it.devices }.distinct()
            )
        }
    }

    companion object {
        val EMPTY = CatalogSearchIndex(
            meiboProducts = emptyList(),
            neMinuteItems = emptyList(),
            allCleanLabels = emptySet(),
            meiboByFullKey = emptyMap(),
            meiboBySubBrandKey = emptyMap(),
            meiboByStrippedKey = emptyMap(),
            neMinuteByFullKey = emptyMap(),
            neMinuteBySubBrandKey = emptyMap(),
            neMinuteByStrippedKey = emptyMap()
        )

        /**
         * Builds the normalized search index ONCE off the main thread.
         */
        fun build(
            meiboProducts: List<ProductItem>,
            neMinuteItems: List<NEMinuteItem>
        ): CatalogSearchIndex {
            val mFull = HashMap<String, MutableList<IndexedMeiboMold>>(2048)
            val mSub = HashMap<String, MutableList<IndexedMeiboMold>>(2048)
            val mStripped = HashMap<String, MutableList<IndexedMeiboMold>>(2048)
            val nFull = HashMap<String, MutableList<IndexedNeMinuteMold>>(4096)
            val nSub = HashMap<String, MutableList<IndexedNeMinuteMold>>(4096)
            val nStripped = HashMap<String, MutableList<IndexedNeMinuteMold>>(4096)
            val allLabels = LinkedHashSet<String>(4096)

            for (product in meiboProducts) {
                val entries = CatalogModelCleaner.extractEntriesForCard(
                    rawLines = product.mobiles,
                    cardTitle = product.title
                )
                if (entries.isEmpty()) continue
                val mold = IndexedMeiboMold(product = product, entries = entries)
                val addedFull = HashSet<String>()
                val addedSub = HashSet<String>()
                val addedStripped = HashSet<String>()
                for (entry in entries) {
                    allLabels.add(entry.displayLabel)
                    val id = entry.identity
                    if (id.fullCompact.isNotEmpty() && addedFull.add(id.fullCompact)) {
                        mFull.getOrPut(id.fullCompact) { ArrayList(2) }.add(mold)
                    }
                    if (id.subBrandCompact.isNotEmpty() && addedSub.add(id.subBrandCompact)) {
                        mSub.getOrPut(id.subBrandCompact) { ArrayList(2) }.add(mold)
                    }
                    if (id.strippedCompact.length >= 2 && addedStripped.add(id.strippedCompact)) {
                        mStripped.getOrPut(id.strippedCompact) { ArrayList(2) }.add(mold)
                    }
                }
            }

            neMinuteItems.forEachIndexed { itemIndex, item ->
                val groups = if (item.deviceGroups.isNotEmpty()) {
                    item.deviceGroups
                } else if (item.compatibleDevices.isNotEmpty()) {
                    listOf(DeviceGroup(groupName = "General", devices = item.compatibleDevices))
                } else {
                    emptyList()
                }
                for (group in groups) {
                    val entries = CatalogModelCleaner.extractEntriesForCard(
                        rawLines = group.devices,
                        cardTitle = item.title
                    )
                    if (entries.isEmpty()) continue
                    val mold = IndexedNeMinuteMold(
                        itemIndex = itemIndex,
                        item = item,
                        group = group,
                        entries = entries
                    )
                    val addedFull = HashSet<String>()
                    val addedSub = HashSet<String>()
                    val addedStripped = HashSet<String>()
                    for (entry in entries) {
                        allLabels.add(entry.displayLabel)
                        val id = entry.identity
                        if (id.fullCompact.isNotEmpty() && addedFull.add(id.fullCompact)) {
                            nFull.getOrPut(id.fullCompact) { ArrayList(2) }.add(mold)
                        }
                        if (id.subBrandCompact.isNotEmpty() && addedSub.add(id.subBrandCompact)) {
                            nSub.getOrPut(id.subBrandCompact) { ArrayList(2) }.add(mold)
                        }
                        if (id.strippedCompact.length >= 2 && addedStripped.add(id.strippedCompact)) {
                            nStripped.getOrPut(id.strippedCompact) { ArrayList(2) }.add(mold)
                        }
                    }
                }
            }

            return CatalogSearchIndex(
                meiboProducts = meiboProducts,
                neMinuteItems = neMinuteItems,
                allCleanLabels = allLabels,
                meiboByFullKey = mFull,
                meiboBySubBrandKey = mSub,
                meiboByStrippedKey = mStripped,
                neMinuteByFullKey = nFull,
                neMinuteBySubBrandKey = nSub,
                neMinuteByStrippedKey = nStripped
            )
        }

        /**
         * Merges compatible models from matched Meibo + NE-Minute molds and removes duplicates
         * ignoring case, spaces, and brand prefixes, while keeping variants (V80, V80 FE, V80 Lite)
         * and conflicting explicit brands (Samsung A55 vs vivo A55) strictly separate.
         */
        internal fun mergeAndDeduplicateModels(
            queryId: BrandNormalization.ModelIdentity,
            meiboMolds: List<IndexedMeiboMold>,
            neMinuteMolds: List<IndexedNeMinuteMold>
        ): List<String> {
            if (meiboMolds.isEmpty() && neMinuteMolds.isEmpty()) return emptyList()

            data class CandidateSlot(
                val label: String,
                val identity: BrandNormalization.ModelIdentity,
                val sourcesMask: Int,
                val count: Int,
                val order: Int
            )

            var seq = 0
            // Group by (strippedCompact -> mutable list of brand buckets) so unbranded entries collapse cleanly
            val byStripped = LinkedHashMap<String, MutableMap<String?, CandidateSlot>>()

            fun record(entry: IndexedModelEntry, sourceBit: Int) {
                val id = entry.identity
                val coreKey = id.strippedCompact.ifBlank { id.fullCompact }
                if (coreKey.length < 2) return

                val brandMap = byStripped.getOrPut(coreKey) { LinkedHashMap() }
                val brandKey = id.brand // null if unbranded
                val existing = brandMap[brandKey]
                if (existing == null) {
                    brandMap[brandKey] = CandidateSlot(
                        label = entry.displayLabel,
                        identity = id,
                        sourcesMask = sourceBit,
                        count = 1,
                        order = seq++
                    )
                } else {
                    brandMap[brandKey] = existing.copy(
                        label = choosePreferredLabel(existing.label, entry.displayLabel),
                        sourcesMask = existing.sourcesMask or sourceBit,
                        count = existing.count + 1
                    )
                }
            }

            for (mold in meiboMolds) {
                for (entry in mold.entries) {
                    record(entry, sourceBit = 1)
                }
            }
            for (mold in neMinuteMolds) {
                for (entry in mold.entries) {
                    record(entry, sourceBit = 2)
                }
            }

            val mergedSlots = ArrayList<CandidateSlot>(byStripped.size)
            for (brandMap in byStripped.values) {
                val unbranded = brandMap[null]
                val brandedEntries = brandMap.entries.filter { it.key != null }
                if (unbranded != null && brandedEntries.size == 1) {
                    // Collapse unbranded duplicate (e.g. "Y04") into its single branded form (e.g. "Vivo Y04")
                    val onlyBranded = brandedEntries.first().value
                    mergedSlots.add(
                        onlyBranded.copy(
                            sourcesMask = onlyBranded.sourcesMask or unbranded.sourcesMask,
                            count = onlyBranded.count + unbranded.count,
                            order = minOf(onlyBranded.order, unbranded.order)
                        )
                    )
                } else if (unbranded != null && brandedEntries.size > 1 && queryId.brand != null) {
                    val targetSlot = brandMap[queryId.brand]
                    if (targetSlot != null) {
                        for ((bKey, slot) in brandMap) {
                            if (bKey == null) continue
                            if (bKey == queryId.brand) {
                                mergedSlots.add(
                                    slot.copy(
                                        sourcesMask = slot.sourcesMask or unbranded.sourcesMask,
                                        count = slot.count + unbranded.count
                                    )
                                )
                            } else {
                                mergedSlots.add(slot)
                            }
                        }
                    } else {
                        mergedSlots.addAll(brandMap.values)
                    }
                } else {
                    mergedSlots.addAll(brandMap.values)
                }
            }

            return mergedSlots
                .sortedWith(
                    compareByDescending<CandidateSlot> { if (it.sourcesMask == 3) 1 else 0 }
                        .thenByDescending { it.count }
                        .thenBy { it.order }
                )
                .map { it.label }
        }

        private fun choosePreferredLabel(existing: String, candidate: String): String {
            val exHasBrand = BrandNormalization.parseIdentity(existing).brand != null
            val candHasBrand = BrandNormalization.parseIdentity(candidate).brand != null
            if (candHasBrand && !exHasBrand) return candidate
            if (exHasBrand && !candHasBrand) return existing

            val exParen = existing.contains('(')
            val candParen = candidate.contains('(')
            if (exParen && !candParen) return candidate
            if (!exParen && candParen) return existing

            val exCompound = existing.startsWith("Vivo iQOO", ignoreCase = true) ||
                existing.startsWith("Xiaomi Redmi", ignoreCase = true) ||
                existing.startsWith("Xiaomi POCO", ignoreCase = true)
            val candCompound = candidate.startsWith("Vivo iQOO", ignoreCase = true) ||
                candidate.startsWith("Xiaomi Redmi", ignoreCase = true) ||
                candidate.startsWith("Xiaomi POCO", ignoreCase = true)
            if (exCompound && !candCompound) return candidate
            if (!exCompound && candCompound) return existing

            return if (candidate.length in 4 until existing.length) candidate else existing
        }
    }
}

/**
 * Cleans raw catalog model strings ONCE when building [CatalogSearchIndex].
 */
internal object CatalogModelCleaner {
    private val SLASH_SPLIT_REGEX = Regex(
        """(?:\s*[,/|;\r\n、，／]+\s*|\s+\+\s+(?!$)|(?<=\w)\+(?=\s+[A-Za-z0-9]))"""
    )
    private val LEADING_SKU_PREFIX_REGEX = Regex("""^(?:[a-z]{1,3})-[a-z0-9\-]+\s+""", RegexOption.IGNORE_CASE)
    private val INTERNAL_MOLD_CODE_REGEX = Regex("""^[A-Z]{1,4}(?:-[A-Z0-9]{1,8}){1,3}$""", RegexOption.IGNORE_CASE)
    private val LEADING_FOR_NOISE_REGEX = Regex("""(?i)^(?:for|compatible\s+with|fits)\s+""")
    private val GLASS_NOISE_REGEX = Regex(
        """(?i)\b(one\s*minute|ne[-\s]*minute|prince\s*glass|300c|bdl|ag\s*glass|hd\s*glass|uv\s*glass|3\s*in\s*1|2\s*in\s*1|5\s*in\s*1|tempered|glass|screen|protector|guard|full\s*glue|glue|prince|hydrogel|soft|film|nano|anti[- ]?shock|original|premium|uv|5d|6d|9d|11d|21d|hd\s*clear|hd|matte|privacy|anti[- ]?glare|anti[- ]?spy|esd|super\s*d|super|og|borderless|clear|black\s*border|curved\s*glass|ceramic|0\.\d+\s*mm)\b"""
    )
    private val NOISY_PACKAGING_TOKEN_REGEX = Regex(
        """(?i)^(?:cla\d*|bdl\d*|300c\d*|one\s*minute(?:\s+\d+\s*in\s*\d+)?|prince(?:\s*glass)?|ag\s*glass|hd\s*glass|uv\s*glass|privacy|matte|kit\d*|pkg\d*|lot\d*|pcs\d*|\d+\s*in\s*\d+)$"""
    )
    private val KNOWN_NO_DIGIT_MODELS_REGEX = Regex(
        """(?i)\b(?:iphone\s+(?:se|xr|xs|x|air)|galaxy\s+(?:z\s+)?(?:fold|flip)|pixel\s+fold|razr(?:\s+ultra|\s+plus)?)\b"""
    )
    private val GLUED_MID_BRAND_REGEX = Regex(
        """(?i)(\d+[a-z]??|pro\+|pro|ultra|plus|lite|neo|max|mini|fe|se|gt|air|turbo|5g|4g|\))(vivo|iqoo|redmi|poco|xiaomi|realme|oppo|oneplus|samsung|honor|huawei|tecno|infinix|itel|nothing|motorola|iphone|ipad)(?=\s+[a-z0-9])"""
    )
    private val SPACED_MID_BRAND_REGEX = Regex(
        """(?i)\s+(?=(vivo|iqoo|redmi|poco|xiaomi|realme|oppo|oneplus|samsung|honor|huawei|tecno|infinix|itel|nothing|motorola|moto|iphone|ipad)\s+[a-z0-9])"""
    )
    private val COMPOUND_BRAND_PREFIX_PAIRS = setOf(
        "samsung galaxy", "xiaomi redmi", "xiaomi poco", "nothing cmf",
        "oppo realme", "huawei honor", "vivo iqoo", "google pixel",
        "motorola moto", "apple iphone", "apple ipad"
    )
    private val NETWORK_AND_FILLER_ONLY_REGEX = Regex(
        """(?i)\b(5g|4g|lte|nfc|tempered|glass|screen|guard|protector)\b"""
    )
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun cleanQueryForLookup(rawQuery: String): String {
        val trimmed = MULTI_SPACE_REGEX.replace(rawQuery.trim(), " ")
        if (trimmed.isEmpty()) return ""
        val cleaned = SmartQueryEngine.normalizeCanonicalChipLabel(trimmed)
        return cleaned.ifBlank { trimmed }
    }

    fun stripNetworkAndFillerOnly(query: String): String {
        val stripped = NETWORK_AND_FILLER_ONLY_REGEX.replace(query, " ")
        return MULTI_SPACE_REGEX.replace(stripped, " ").trim()
    }

    fun extractEntriesForCard(
        rawLines: List<String>,
        cardTitle: String
    ): List<IndexedModelEntry> {
        val cleanedTitle = LEADING_SKU_PREFIX_REGEX.replace(cardTitle, "").trim()
        val splitParts = ArrayList<String>(rawLines.size + 4)
        for (raw in rawLines) {
            splitCatalogEntry(raw, splitParts)
        }
        if (cleanedTitle.isNotBlank()) {
            splitCatalogEntry(cleanedTitle, splitParts)
        }

        val cleanedModels = ArrayList<String>(splitParts.size)
        val distinctBrands = HashSet<String>()
        for (part in splitParts) {
            val cleaned = cleanCatalogModelName(part) ?: continue
            cleanedModels.add(cleaned)
            BrandNormalization.parseIdentity(cleaned).brand?.let { distinctBrands.add(it) }
        }

        val titleBrand = BrandNormalization.parseIdentity(
            SmartQueryEngine.normalizeCatalogModelLabel(cleanedTitle)
        ).brand
        val inferredBrand = if (distinctBrands.size <= 1) titleBrand else null

        val result = ArrayList<IndexedModelEntry>(cleanedModels.size)
        val seenKeys = HashSet<String>()
        for (cleaned in cleanedModels) {
            val id = BrandNormalization.parseIdentity(cleaned)
            val labeled = if (inferredBrand != null &&
                id.brand == null &&
                cleaned.any(Char::isDigit) &&
                cleaned.length <= 10 &&
                !containsKnownBrandWord(cleaned)
            ) {
                val brandDisplay = inferredBrand.replaceFirstChar { it.uppercase(Locale.ROOT) }
                SmartQueryEngine.normalizeCanonicalChipLabel("$brandDisplay $cleaned").ifBlank { cleaned }
            } else {
                cleaned
            }
            val finalId = BrandNormalization.parseIdentity(labeled)
            val dedupKey = "${finalId.brand.orEmpty()}|${finalId.strippedCompact}"
            if (finalId.strippedCompact.length >= 2 && seenKeys.add(dedupKey)) {
                result.add(IndexedModelEntry(displayLabel = labeled, identity = finalId))
            }
        }
        return result
    }

    private fun containsKnownBrandWord(label: String): Boolean {
        val tokens = label.lowercase(Locale.ROOT).split(Regex("""[\s\-/+]+"""))
        val brandWords = setOf(
            "iqoo", "nothing", "cmf", "phone", "moto", "motorola", "mt", "redmi", "poco",
            "xiaomi", "realme", "narzo", "oppo", "reno", "find", "oneplus", "nord",
            "samsung", "galaxy", "honor", "huawei", "mate", "nova", "iphone", "ipad",
            "apple", "google", "pixel", "tecno", "spark", "camon", "pova", "infinix",
            "itel", "nokia", "hmd", "lava", "sony", "xperia", "asus", "rog", "lenovo",
            "nubia", "zte", "meizu", "vivo"
        )
        return tokens.any { it in brandWords }
    }

    private fun splitCatalogEntry(raw: String, out: MutableList<String>) {
        if (raw.isBlank()) return
        val withGluedSplits = GLUED_MID_BRAND_REGEX.replace(raw) { match ->
            "${match.groupValues[1]} / ${match.groupValues[2]}"
        }
        val baseParts = withGluedSplits.split(SLASH_SPLIT_REGEX)
        for (part in baseParts) {
            val trimmed = part.trim()
            if (trimmed.length < 2) continue
            var lastIndex = 0
            for (match in SPACED_MID_BRAND_REGEX.findAll(trimmed)) {
                val splitAt = match.range.first
                if (splitAt <= lastIndex) continue
                val beforeChunk = trimmed.substring(lastIndex, splitAt).trim()
                val prevWord = beforeChunk.substringAfterLast(' ').lowercase(Locale.ROOT)
                val nextBrand = match.groupValues[1].lowercase(Locale.ROOT)
                if ("$prevWord $nextBrand" in COMPOUND_BRAND_PREFIX_PAIRS) {
                    continue
                }
                if (beforeChunk.length >= 3) {
                    out.add(beforeChunk)
                    lastIndex = match.range.last + 1
                }
            }
            val tail = trimmed.substring(lastIndex).trim()
            if (tail.length >= 2) {
                out.add(tail)
            }
        }
    }

    fun cleanCatalogModelName(raw: String): String? {
        val rawTrimmed = raw.trim()
        if (rawTrimmed.length < 3) return null
        if (INTERNAL_MOLD_CODE_REGEX.matches(rawTrimmed)) return null
        if (NOISY_PACKAGING_TOKEN_REGEX.matches(rawTrimmed)) return null

        val withoutPrefix = LEADING_FOR_NOISE_REGEX.replace(
            LEADING_SKU_PREFIX_REGEX.replace(rawTrimmed, "").trim(),
            ""
        ).trim()
        if (withoutPrefix.isBlank() || INTERNAL_MOLD_CODE_REGEX.matches(withoutPrefix)) return null

        val translated = SmartQueryEngine.normalizeCatalogModelLabel(withoutPrefix)
        if (translated.isBlank()) return null
        val noGlassNoise = GLASS_NOISE_REGEX.replace(translated, " ").trim()
        val canonical = SmartQueryEngine.normalizeCanonicalChipLabel(noGlassNoise)
        if (canonical.length < 3 || canonical.length > 64) return null
        if (INTERNAL_MOLD_CODE_REGEX.matches(canonical)) return null
        if (NOISY_PACKAGING_TOKEN_REGEX.matches(canonical)) return null
        if (!canonical.any { it.isLetter() }) return null
        if (!canonical.any { it.isDigit() } && !KNOWN_NO_DIGIT_MODELS_REGEX.containsMatchIn(canonical)) {
            return null
        }
        val lower = canonical.lowercase(Locale.ROOT)
        if (lower.startsWith("model code") ||
            lower.startsWith("special glue") ||
            lower == "general" ||
            lower == "universal" ||
            lower == "universal notch" ||
            lower == "notch" ||
            lower == "glass" ||
            lower == "prince" ||
            lower == "for"
        ) {
            return null
        }
        return canonical
    }
}

/**
 * Persists BOTH full API catalogs (Meibo + NE-Minute) permanently in `filesDir`,
 * refreshes both in the background in parallel, and builds [CatalogSearchIndex] once
 * on [Dispatchers.Default] for instantaneous 0-network local searches.
 */
class CatalogIndexRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val meiboRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }

    private val meiboFile: File by lazy { File(appContext.filesDir, "meibo_full_catalog_v1.json") }
    private val neMinuteFile: File by lazy { File(appContext.filesDir, "neminute_full_catalog_v1.json") }
    private val categoriesFile: File by lazy { File(appContext.filesDir, "meibo_categories_full_v1.json") }

    @Volatile
    private var currentIndex: CatalogSearchIndex = CatalogSearchIndex.EMPTY

    private val loadMutex = Mutex()
    private val refreshMutex = Mutex()

    @Volatile
    private var lastRefreshCompletedMs: Long = 0L

    private val _indexVersion = MutableStateFlow(0L)
    val indexVersion: StateFlow<Long> = _indexVersion.asStateFlow()

    private val _meiboCategories = MutableStateFlow<List<CategoryItem>>(emptyList())
    val meiboCategories: StateFlow<List<CategoryItem>> = _meiboCategories.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    internal fun getCurrentIndex(): CatalogSearchIndex = currentIndex

    /**
     * Loads saved local catalogs from `filesDir` and builds [CatalogSearchIndex] ONCE
     * off the main thread ([Dispatchers.Default]). Safe to call repeatedly.
     */
    internal suspend fun ensureLocalIndexLoaded(): CatalogSearchIndex {
        if (!currentIndex.isEmpty) return currentIndex
        return loadMutex.withLock {
            if (!currentIndex.isEmpty) return@withLock currentIndex

            val (meiboList, neMinuteList, catsList) = withContext(Dispatchers.IO) {
                val cats = loadCategoriesFromFile().ifEmpty {
                    meiboRepository.loadCategoriesFromDisk(appContext)
                }
                val meibo = loadMeiboCatalogFromFile().ifEmpty {
                    meiboRepository.loadProductsSnapshotFromDisk(appContext)
                }
                val neMinute = loadNeMinuteCatalogFromFile()
                Triple(meibo, neMinute, cats)
            }

            if (catsList.isNotEmpty() && _meiboCategories.value.isEmpty()) {
                _meiboCategories.value = catsList
            }

            if (meiboList.isNotEmpty() || neMinuteList.isNotEmpty()) {
                val built = withContext(Dispatchers.Default) {
                    CatalogSearchIndex.build(meiboList, neMinuteList)
                }
                currentIndex = built
                _indexVersion.value += 1L
                Log.i(
                    CATALOG_INDEX_TAG,
                    "Loaded local catalog index | meibo=${meiboList.size} neMinute=${neMinuteList.size}"
                )
            }
            currentIndex
        }
    }

    /**
     * Searches the on-device index instantly if already cached locally; if neither catalog
     * has ever been saved yet, waits for an initial parallel catalog fetch first.
     */
    internal suspend fun searchLocalInstantOrFetch(
        query: String,
        meiboCategoryId: String = "",
        forceRefresh: Boolean = false
    ): CatalogSearchOutcome {
        val index = ensureLocalIndexLoaded()
        if (forceRefresh || index.isEmpty) {
            val refreshed = refreshBothCatalogsInParallel(force = true)
            if (!refreshed.isEmpty) {
                return withContext(Dispatchers.Default) {
                    refreshed.search(rawQuery = query, meiboCategoryId = meiboCategoryId)
                }
            }
        }
        return withContext(Dispatchers.Default) {
            currentIndex.search(rawQuery = query, meiboCategoryId = meiboCategoryId)
        }
    }

    /**
     * Fetches BOTH full catalogs (Meibo + NE-Minute) strictly in parallel on [Dispatchers.IO],
     * persists them permanently in `filesDir`, and rebuilds [CatalogSearchIndex] ONCE on
     * [Dispatchers.Default].
     */
    internal suspend fun refreshBothCatalogsInParallel(force: Boolean = false): CatalogSearchIndex {
        return refreshMutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && !currentIndex.isEmpty && (now - lastRefreshCompletedMs) < 120_000L) {
                return@withLock currentIndex
            }

            _isRefreshing.value = true
            try {
                // Ensure existing disk copy is loaded first if needed as fallback
                val existingSnapshot = ensureLocalIndexLoaded()

                val fetchResult = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val meiboDeferred: Deferred<List<ProductItem>?> = async {
                            try {
                                fetchFullMeiboCatalog()
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                Log.w(CATALOG_INDEX_TAG, "Parallel Meibo full fetch failed: ${t.message}")
                                null
                            }
                        }
                        val neMinuteDeferred: Deferred<List<NEMinuteItem>?> = async {
                            try {
                                fetchFullNeMinuteCatalog()
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                Log.w(CATALOG_INDEX_TAG, "Parallel NE-Minute full fetch failed: ${t.message}")
                                null
                            }
                        }
                        val catsDeferred: Deferred<List<CategoryItem>?> = async {
                            try {
                                meiboRepository.fetchCategories(forceRefresh = true, context = appContext)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                Log.w(CATALOG_INDEX_TAG, "Category refresh failed: ${t.message}")
                                null
                            }
                        }

                        val freshMeibo = meiboDeferred.await()
                        val freshNeMinute = neMinuteDeferred.await()
                        val freshCats = catsDeferred.await()

                        if (!freshMeibo.isNullOrEmpty()) {
                            saveMeiboCatalogToFile(freshMeibo)
                        }
                        if (!freshNeMinute.isNullOrEmpty()) {
                            saveNeMinuteCatalogToFile(freshNeMinute)
                        }
                        if (!freshCats.isNullOrEmpty()) {
                            saveCategoriesToFile(freshCats)
                            meiboRepository.saveCategoriesToDisk(appContext, freshCats)
                        }

                        Triple(freshMeibo, freshNeMinute, freshCats)
                    }
                }

                val (freshMeibo, freshNeMinute, freshCats) = fetchResult
                if (!freshCats.isNullOrEmpty()) {
                    _meiboCategories.value = freshCats
                }

                val nextMeibo = freshMeibo?.takeIf { it.isNotEmpty() } ?: existingSnapshot.meiboProducts
                val nextNeMinute = freshNeMinute?.takeIf { it.isNotEmpty() } ?: existingSnapshot.neMinuteItems

                if (freshMeibo != null || freshNeMinute != null) {
                    val rebuilt = withContext(Dispatchers.Default) {
                        CatalogSearchIndex.build(nextMeibo, nextNeMinute)
                    }
                    currentIndex = rebuilt
                    lastRefreshCompletedMs = System.currentTimeMillis()
                    _indexVersion.value += 1L
                    Log.i(
                        CATALOG_INDEX_TAG,
                        "Parallel catalog refresh complete | meibo=${nextMeibo.size} neMinute=${nextNeMinute.size}"
                    )
                }
                currentIndex
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun fetchFullMeiboCatalog(): List<ProductItem> {
        val all = ArrayList<ProductItem>(1024)
        val seenIds = HashSet<String>(1024)
        var pageIndex = 1
        while (pageIndex <= 10) {
            val page = meiboRepository.fetchProducts(
                categoryId = "",
                keyword = "",
                pageIndex = pageIndex,
                context = appContext,
                bypassCache = true
            )
            if (page.isEmpty()) break
            for (item in page) {
                if (seenIds.add(item.id)) {
                    all.add(item)
                }
            }
            if (page.size < 2000) break
            pageIndex++
        }
        return all
    }

    private fun fetchFullNeMinuteCatalog(): List<NEMinuteItem> {
        return neMinuteScraper.scrapeProductModels(keyword = "", bypassCache = true)
    }

    private fun saveMeiboCatalogToFile(products: List<ProductItem>) {
        if (products.isEmpty()) return
        try {
            val arr = JSONArray()
            for (p in products) {
                val mobArr = JSONArray()
                p.mobiles.forEach { mobArr.put(it) }
                arr.put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("title", p.title)
                        put("goodsNo", p.goodsNo)
                        put("description", p.description)
                        put("categoryId", p.categoryId)
                        put("categoryTitle", p.categoryTitle)
                        put("imageUrl", p.imageUrl)
                        put("mobiles", mobArr)
                        put("stock", p.stock)
                        put("price", p.price)
                    }
                )
            }
            writeAtomicText(meiboFile, arr.toString())
        } catch (t: Throwable) {
            Log.w(CATALOG_INDEX_TAG, "Failed saving Meibo catalog: ${t.message}")
        }
    }

    private fun loadMeiboCatalogFromFile(): List<ProductItem> {
        return try {
            if (!meiboFile.exists() || meiboFile.length() == 0L) return emptyList()
            val arr = JSONArray(meiboFile.readText(Charsets.UTF_8))
            val out = ArrayList<ProductItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mobsArr = obj.optJSONArray("mobiles")
                val mobs = if (mobsArr != null) {
                    ArrayList<String>(mobsArr.length()).apply {
                        for (j in 0 until mobsArr.length()) {
                            val s = mobsArr.optString(j, "")
                            if (s.isNotEmpty()) add(s)
                        }
                    }
                } else {
                    emptyList()
                }
                out.add(
                    ProductItem(
                        id = obj.optString("id", ""),
                        title = obj.optString("title", ""),
                        goodsNo = obj.optString("goodsNo", ""),
                        description = obj.optString("description", ""),
                        categoryId = obj.optString("categoryId", ""),
                        categoryTitle = obj.optString("categoryTitle", ""),
                        imageUrl = obj.optString("imageUrl", ""),
                        mobiles = mobs,
                        stock = obj.optInt("stock", 0),
                        price = obj.optDouble("price", 0.0)
                    )
                )
            }
            out
        } catch (t: Throwable) {
            Log.w(CATALOG_INDEX_TAG, "Failed loading Meibo catalog: ${t.message}")
            emptyList()
        }
    }

    private fun saveNeMinuteCatalogToFile(items: List<NEMinuteItem>) {
        if (items.isEmpty()) return
        try {
            val arr = JSONArray()
            for (item in items) {
                val devArr = JSONArray()
                item.compatibleDevices.forEach { devArr.put(it) }
                val groupArr = JSONArray()
                for (g in item.deviceGroups) {
                    val gDevs = JSONArray()
                    g.devices.forEach { gDevs.put(it) }
                    groupArr.put(
                        JSONObject().apply {
                            put("groupName", g.groupName)
                            put("devices", gDevs)
                        }
                    )
                }
                arr.put(
                    JSONObject().apply {
                        put("title", item.title)
                        put("type", item.type)
                        put("imageUrl", item.imageUrl)
                        put("compatibleDevices", devArr)
                        put("deviceGroups", groupArr)
                    }
                )
            }
            writeAtomicText(neMinuteFile, arr.toString())
        } catch (t: Throwable) {
            Log.w(CATALOG_INDEX_TAG, "Failed saving NE-Minute catalog: ${t.message}")
        }
    }

    private fun loadNeMinuteCatalogFromFile(): List<NEMinuteItem> {
        return try {
            if (!neMinuteFile.exists() || neMinuteFile.length() == 0L) return emptyList()
            val arr = JSONArray(neMinuteFile.readText(Charsets.UTF_8))
            val out = ArrayList<NEMinuteItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val devsArr = obj.optJSONArray("compatibleDevices")
                val devs = if (devsArr != null) {
                    ArrayList<String>(devsArr.length()).apply {
                        for (j in 0 until devsArr.length()) {
                            val d = devsArr.optString(j, "")
                            if (d.isNotEmpty()) add(d)
                        }
                    }
                } else {
                    emptyList()
                }

                val groupsArr = obj.optJSONArray("deviceGroups")
                val groups = if (groupsArr != null) {
                    ArrayList<DeviceGroup>(groupsArr.length()).apply {
                        for (j in 0 until groupsArr.length()) {
                            val gObj = groupsArr.optJSONObject(j) ?: continue
                            val gDevsArr = gObj.optJSONArray("devices")
                            val gDevs = if (gDevsArr != null) {
                                ArrayList<String>(gDevsArr.length()).apply {
                                    for (k in 0 until gDevsArr.length()) {
                                        val gd = gDevsArr.optString(k, "")
                                        if (gd.isNotEmpty()) add(gd)
                                    }
                                }
                            } else {
                                emptyList()
                            }
                            add(
                                DeviceGroup(
                                    groupName = gObj.optString("groupName", "General"),
                                    devices = gDevs
                                )
                            )
                        }
                    }
                } else {
                    emptyList()
                }

                out.add(
                    NEMinuteItem(
                        title = obj.optString("title", ""),
                        type = obj.optString("type", ""),
                        imageUrl = obj.optString("imageUrl", ""),
                        compatibleDevices = devs,
                        deviceGroups = groups
                    )
                )
            }
            out
        } catch (t: Throwable) {
            Log.w(CATALOG_INDEX_TAG, "Failed loading NE-Minute catalog: ${t.message}")
            emptyList()
        }
    }

    private fun saveCategoriesToFile(categories: List<CategoryItem>) {
        if (categories.isEmpty()) return
        try {
            val arr = JSONArray()
            for (c in categories) {
                arr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("title", c.title)
                        if (c.parentTitle != null) put("parentTitle", c.parentTitle)
                    }
                )
            }
            writeAtomicText(categoriesFile, arr.toString())
        } catch (_: Throwable) {
        }
    }

    private fun loadCategoriesFromFile(): List<CategoryItem> {
        return try {
            if (!categoriesFile.exists() || categoriesFile.length() == 0L) return emptyList()
            val arr = JSONArray(categoriesFile.readText(Charsets.UTF_8))
            val list = ArrayList<CategoryItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val title = obj.optString("title", "")
                val parent = obj.optString("parentTitle", "").takeIf { it.isNotEmpty() }
                if (id.isNotEmpty() && title.isNotEmpty()) {
                    list.add(CategoryItem(id, title, parent))
                }
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun writeAtomicText(target: File, content: String) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }

    companion object {
        @Volatile
        private var instance: CatalogIndexRepository? = null

        fun getInstance(context: Context): CatalogIndexRepository {
            return instance ?: synchronized(this) {
                instance ?: CatalogIndexRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
