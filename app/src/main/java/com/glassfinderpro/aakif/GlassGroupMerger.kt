package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import java.util.Locale

/**
 * One merged tempered-glass compatibility group combining identical model lists across
 * Meibo and NE-Minute into a single card with concise glass-type labels (e.g. `300C BDL`,
 * `AG`, `Privacy`, `HD`). The searched model itself is never repeated inside [models].
 */
@Immutable
data class MergedGlassGroup(
    val id: String,
    val glassLabels: List<String>,
    val models: List<String>
)

object GlassGroupMerger {

    private val LEADING_BRAND_PREFIX_REGEX = Regex(
        """(?i)^(?:one\s+minute|ne[\s-]*minute|prince\s+glass|prince)\s+"""
    )
    private val MODEL_CODE_STRIP_REGEX = Regex(
        """(?i)(?:\s*[(\[（【]\s*model\s*code\s*[)\]）】]|\bmodel\s*code\s*[:：]?\s*)"""
    )
    private val TRAILING_SERIES_REGEX = Regex("""(?i)\s+seri(?:es|se)\b""")
    private val TRAILING_GLASS_REGEX = Regex("""(?i)\s+glass\b""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val NON_ALNUM_KEEP_PLUS_REGEX = Regex("""[^a-z0-9+]+""")

    private const val DEDICATED_SIGNATURE = "__DEDICATED_ONLY__"

    /**
     * Converts a raw Meibo or NE-Minute glass category/title into a crisp short badge label:
     * - `"300C BDL"` -> `"300C BDL"`
     * - `"AG GLASS"` -> `"AG"`
     * - `"PRIVACY GLASS"` -> `"Privacy"`
     * - `"HD GLASS"` -> `"HD"`
     * - `"UV GLASS"` -> `"UV"`
     * - `"3D FULL GLUE"` -> `"3D Full Glue"`
     * - `"ONE MINUTE ARC GLASS"` -> `"Arc"`
     * - `"ONE MINUTE ARC PRIVACY GLASS"` -> `"Arc Privacy"`
     */
    fun formatShortGlassLabel(raw: String): String {
        var cleaned = MODEL_CODE_STRIP_REGEX.replace(raw.trim(), "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (cleaned.isEmpty() || ExactModelMatcher.isGlassCodeOrNonModel(cleaned)) {
            return "Tempered Glass"
        }

        // Strip redundant distributor prefixes (e.g. "ONE MINUTE", "PRINCE GLASS")
        var stripped = LEADING_BRAND_PREFIX_REGEX.replace(cleaned, "").trim()
        if (stripped.isNotEmpty()) {
            cleaned = stripped
        }

        // Strip redundant trailing "SERIES" / "SERISE"
        stripped = TRAILING_SERIES_REGEX.replace(cleaned, "").trim()
        if (stripped.isNotEmpty()) {
            cleaned = stripped
        }

        // Strip redundant trailing "GLASS" unless it would leave the label empty or just "Tempered"
        stripped = TRAILING_GLASS_REGEX.replace(cleaned, "").trim()
        if (stripped.isNotEmpty() && !stripped.equals("tempered", ignoreCase = true)) {
            cleaned = stripped
        }

        return ExactModelMatcher.formatGlassTypeLabel(cleaned)
    }

    fun formatMeiboShortLabel(product: ProductItem): String {
        return formatShortGlassLabel(ExactModelMatcher.formatMeiboGlassType(product))
    }

    fun formatNeMinuteShortLabel(item: NEMinuteItem): String {
        val rawTitle = item.title.trim()
        val rawType = item.type.trim()
        val titleLabel = if (rawTitle.isNotEmpty() && !ExactModelMatcher.isGlassCodeOrNonModel(rawTitle)) {
            formatShortGlassLabel(rawTitle)
        } else {
            ""
        }
        val typeLabel = if (rawType.isNotEmpty() && !ExactModelMatcher.isGlassCodeOrNonModel(rawType)) {
            formatShortGlassLabel(rawType)
        } else {
            ""
        }
        return when {
            titleLabel.isNotEmpty() && titleLabel != "Tempered Glass" -> {
                if (typeLabel.equals("UV", ignoreCase = true) &&
                    !titleLabel.contains("UV", ignoreCase = true)
                ) {
                    "UV $titleLabel"
                } else {
                    titleLabel
                }
            }
            typeLabel.isNotEmpty() -> typeLabel
            else -> "Tempered Glass"
        }
    }

    /**
     * Merges matched Meibo and NE-Minute glass groups whose compatible model lists are identical
     * into a single [MergedGlassGroup] with all matching glass types as small labels.
     * Groups with different model lists remain separate cards.
     *
     * Rules enforced:
     * - Never repeats the searched model inside its own compatible models list.
     * - Hides sibling variants of the searched model (same brand + base name, different suffix).
     * - Respects 4G vs 5G separation whenever both versions exist.
     */
    fun mergeGroups(
        query: String,
        meiboProducts: List<ProductItem>,
        neMinuteItems: List<NEMinuteItem>,
        dualNetworkModels: Set<String> = emptySet()
    ): List<MergedGlassGroup> {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) return emptyList()
        val queryKey = ExactModelMatcher.parseKey(trimmedQuery)
        if (!queryKey.isValid) return emptyList()

        val queryIsDual = queryKey.compactModel in dualNetworkModels ||
            CatalogCorrections.isDualNetworkModel(queryKey)

        data class RawGroupInput(
            val label: String,
            val parsedEntries: List<ExactModelMatcher.ParsedModel>
        )

        val allowedMeibo = BlockedGlassTypeFilter.filterAllowedMeiboProducts(meiboProducts)
        val allowedNeMinute = BlockedGlassTypeFilter.filterAllowedNeMinuteItems(neMinuteItems)

        val rawGroups = ArrayList<RawGroupInput>(allowedMeibo.size + allowedNeMinute.size * 2)

        for (product in allowedMeibo) {
            val entries = ExactModelMatcher.extractMeiboGroupModels(product)
            if (entries.isEmpty()) continue
            rawGroups.add(
                RawGroupInput(
                    label = formatMeiboShortLabel(product),
                    parsedEntries = entries
                )
            )
        }

        for (item in allowedNeMinute) {
            val label = formatNeMinuteShortLabel(item)
            val groups = if (item.deviceGroups.isNotEmpty()) {
                item.deviceGroups
            } else if (item.compatibleDevices.isNotEmpty()) {
                listOf(DeviceGroup(groupName = "General", devices = item.compatibleDevices))
            } else {
                emptyList()
            }
            for (group in groups) {
                val entries = ExactModelMatcher.extractNeMinuteGroupModels(group)
                if (entries.isEmpty()) continue
                rawGroups.add(RawGroupInput(label = label, parsedEntries = entries))
            }
        }

        if (rawGroups.isEmpty()) return emptyList()

        // Cross-group brand disambiguation: if one glass group lists "V80 Lite" (unbranded)
        // and another lists "Vivo V80 Lite" (branded) with no conflicting second brand for "v80lite",
        // treat them as the exact same model and prefer the branded display label so cards like
        // "3D Full Glue" and "UV" merge cleanly into one card.
        val brandsByModelBucket = HashMap<Pair<String, String>, MutableSet<String>>()
        val brandsByModel = HashMap<String, MutableSet<String>>()
        val preferredDisplayBySig = HashMap<String, String>()

        if (queryKey.brand != null) {
            val qBucket = queryKey.compactModel to CatalogSearchIndex.networkBucketFor(queryKey, dualNetworkModels)
            brandsByModelBucket.getOrPut(qBucket) { LinkedHashSet() }.add(queryKey.brand)
            brandsByModel.getOrPut(queryKey.compactModel) { LinkedHashSet() }.add(queryKey.brand)
        }

        for (rawGroup in rawGroups) {
            for (entry in rawGroup.parsedEntries) {
                val key = entry.key
                if (!key.isValid) continue
                val brand = key.brand ?: continue
                val netBucket = CatalogSearchIndex.networkBucketFor(key, dualNetworkModels)
                val modelBucket = key.compactModel to netBucket
                brandsByModelBucket.getOrPut(modelBucket) { LinkedHashSet() }.add(brand)
                brandsByModel.getOrPut(key.compactModel) { LinkedHashSet() }.add(brand)

                val sig = "$brand|${key.compactModel}|$netBucket"
                val currentBest = preferredDisplayBySig[sig]
                if (currentBest == null || isBetterDisplayName(currentBest, entry.displayName)) {
                    preferredDisplayBySig[sig] = entry.displayName
                }
            }
        }

        data class GroupAccumulator(
            val signature: String,
            val labelsByLower: LinkedHashMap<String, String>,
            val modelsBySig: LinkedHashMap<String, String>
        )

        val mergedBySignature = LinkedHashMap<String, GroupAccumulator>()

        for (rawGroup in rawGroups) {
            val filteredModels = extractOtherCompatibleModels(
                entries = rawGroup.parsedEntries,
                queryKey = queryKey,
                queryIsDual = queryIsDual,
                dualNetworkModels = dualNetworkModels,
                brandsByModelBucket = brandsByModelBucket,
                brandsByModel = brandsByModel,
                preferredDisplayBySig = preferredDisplayBySig
            )

            val signature = if (filteredModels.isEmpty()) {
                DEDICATED_SIGNATURE
            } else {
                filteredModels.map { it.canonicalSignature }.sorted().joinToString("||")
            }

            val existing = mergedBySignature[signature]
            val labelKey = rawGroup.label.lowercase(Locale.ROOT)
            if (existing == null) {
                val labels = LinkedHashMap<String, String>()
                labels[labelKey] = rawGroup.label
                val modelsMap = LinkedHashMap<String, String>(filteredModels.size)
                for (m in filteredModels) {
                    modelsMap[m.canonicalSignature] = m.displayName
                }
                mergedBySignature[signature] = GroupAccumulator(
                    signature = signature,
                    labelsByLower = labels,
                    modelsBySig = modelsMap
                )
            } else {
                existing.labelsByLower.putIfAbsent(labelKey, rawGroup.label)
                for (m in filteredModels) {
                    val cur = existing.modelsBySig[m.canonicalSignature]
                    if (cur != null && isBetterDisplayName(cur, m.displayName)) {
                        existing.modelsBySig[m.canonicalSignature] = m.displayName
                    }
                }
            }
        }

        val sortedAccumulators = mergedBySignature.values.sortedWith(
            compareByDescending<GroupAccumulator> { if (it.modelsBySig.isNotEmpty()) 1 else 0 }
                .thenByDescending { it.labelsByLower.size }
        )

        return sortedAccumulators.mapIndexed { idx, acc ->
            MergedGlassGroup(
                id = "merged_group_${idx}_${acc.signature.hashCode()}",
                glassLabels = acc.labelsByLower.values.toList(),
                models = acc.modelsBySig.values.toList()
            )
        }
    }

    private fun isBetterDisplayName(existing: String, candidate: String): Boolean {
        val exHasBrand = ExactModelMatcher.parseKey(existing).brand != null
        val candHasBrand = ExactModelMatcher.parseKey(candidate).brand != null
        if (candHasBrand && !exHasBrand) return true
        if (exHasBrand && !candHasBrand) return false
        return candidate.length in 3 until existing.length
    }

    private data class CanonicalModelItem(
        val canonicalSignature: String,
        val displayName: String,
        val key: ExactModelMatcher.ModelKey
    )

    private fun extractOtherCompatibleModels(
        entries: List<ExactModelMatcher.ParsedModel>,
        queryKey: ExactModelMatcher.ModelKey,
        queryIsDual: Boolean,
        dualNetworkModels: Set<String>,
        brandsByModelBucket: Map<Pair<String, String>, Set<String>>,
        brandsByModel: Map<String, Set<String>>,
        preferredDisplayBySig: Map<String, String>
    ): List<CanonicalModelItem> {
        val byModelBucket = LinkedHashMap<Pair<String, String>, MutableMap<String?, CanonicalModelItem>>()

        for (entry in entries) {
            val key = entry.key
            if (!key.isValid) continue
            // Never repeat the searched model itself inside its own list
            if (ExactModelMatcher.isExactMatch(key, queryKey, modelHasBoth4GAnd5G = queryIsDual)) continue
            // Hide sibling variants of the searched model
            if (ExactModelMatcher.isSiblingVariantOfQuery(key, queryKey, modelHasBoth4GAnd5G = queryIsDual)) continue

            val netBucket = CatalogSearchIndex.networkBucketFor(key, dualNetworkModels)
            val modelBucket = key.compactModel to netBucket
            val resolvedBrand = key.brand
                ?: brandsByModelBucket[modelBucket]?.singleOrNull()
                ?: brandsByModel[key.compactModel]?.singleOrNull()

            val brandMap = byModelBucket.getOrPut(modelBucket) { LinkedHashMap() }
            val sig = "${resolvedBrand.orEmpty()}|${key.compactModel}|$netBucket"
            val preferredLabel = preferredDisplayBySig[sig] ?: entry.displayName
            val existing = brandMap[resolvedBrand]
            if (existing == null) {
                brandMap[resolvedBrand] = CanonicalModelItem(
                    canonicalSignature = sig,
                    displayName = preferredLabel,
                    key = if (resolvedBrand != null && key.brand == null) {
                        key.copy(brand = resolvedBrand)
                    } else {
                        key
                    }
                )
            } else if (isBetterDisplayName(existing.displayName, preferredLabel)) {
                brandMap[resolvedBrand] = existing.copy(displayName = preferredLabel)
            }
        }

        val deduped = ArrayList<CanonicalModelItem>(byModelBucket.size)
        for (brandMap in byModelBucket.values) {
            val unbranded = brandMap[null]
            val branded = brandMap.entries.filter { it.key != null }
            if (unbranded != null && branded.size == 1) {
                deduped.add(branded.first().value)
            } else {
                deduped.addAll(brandMap.values)
            }
        }
        return deduped
    }

    /**
     * Clean single-block Copy text for all merged glass cards.
     * Excludes internal mold codes and never repeats the searched model inside its own list.
     */
    fun formatCopyText(query: String, groups: List<MergedGlassGroup>): String {
        if (groups.isEmpty()) return "No glass found"
        val cleanQuery = query.trim()
        return buildString {
            if (cleanQuery.isNotEmpty()) {
                appendLine(cleanQuery)
            }
            groups.forEachIndexed { index, group ->
                if (index > 0 || cleanQuery.isNotEmpty()) appendLine()
                if (group.glassLabels.isNotEmpty()) {
                    appendLine(group.glassLabels.joinToString(" • "))
                }
                if (group.models.isEmpty()) {
                    appendLine("No other shared models")
                } else {
                    group.models.forEach { model ->
                        appendLine("- $model")
                    }
                }
            }
        }.trim()
    }

    /**
     * Clean single-block WhatsApp / Share text for all merged glass cards.
     */
    fun formatShareText(query: String, groups: List<MergedGlassGroup>): String {
        if (groups.isEmpty()) return "No glass found for ${query.trim()}"
        val cleanQuery = query.trim()
        return buildString {
            appendLine("Tempered Glass Match: $cleanQuery")
            groups.forEach { group ->
                appendLine()
                if (group.glassLabels.isNotEmpty()) {
                    appendLine(group.glassLabels.joinToString(" • "))
                }
                if (group.models.isEmpty()) {
                    appendLine("No other shared models")
                } else {
                    group.models.forEach { model ->
                        appendLine("- $model")
                    }
                }
            }
            appendLine()
            append("— Glass Finder by AAKIF")
        }.trim()
    }

    /**
     * Strict typed-text suggestion matcher for autocomplete dropdown:
     * normalizes both the typed text and candidate model/brand into the unified compact key
     * (lowercase, spaces & hyphens removed, `'+'` kept, `moto` -> `motorola`, `1+` / `one plus` ->
     * `oneplus`, optional Samsung `galaxy`) so typing `"motog3"`, `"1+12"`, `"samsunga5"`,
     * `"redminote13"`, or `"vivot5"` matches immediately without fuzzy guessing.
     */
    fun matchesTypedQuery(
        candidateModel: String,
        candidateBrand: String,
        typedQuery: String
    ): Boolean {
        val typedCompact = ExactModelMatcher.toCompactSearchKey(typedQuery)
        if (typedCompact.isEmpty()) return false

        val candModelCompact = ExactModelMatcher.toCompactSearchKey(candidateModel)
        val candBrandCompact = ExactModelMatcher.toCompactSearchKey(candidateBrand)
        val candFullCompact = if (candBrandCompact.isNotEmpty() && !candModelCompact.startsWith(candBrandCompact)) {
            ExactModelMatcher.toCompactSearchKey("$candidateBrand $candidateModel")
        } else {
            candModelCompact
        }

        if (candFullCompact.contains(typedCompact) || candModelCompact.contains(typedCompact)) {
            return true
        }

        // Also allow spaced multi-word queries where tokens appear in any order or with a gap
        // (e.g. "Samsung 54" matching "Samsung Galaxy A54"), normalizing brand short forms per token.
        val qClean = NON_ALNUM_KEEP_PLUS_REGEX.replace(typedQuery.trim().lowercase(Locale.ROOT), " ").trim()
        val queryTokens = qClean.split(' ').filter { it.isNotEmpty() }
        if (queryTokens.size <= 1) return false

        return queryTokens.all { rawToken ->
            val normalizedToken = when (rawToken) {
                "moto" -> "motorola"
                "1+" -> "oneplus"
                "galaxy" -> ""
                else -> rawToken
            }
            normalizedToken.isEmpty() ||
                candFullCompact.contains(normalizedToken) ||
                candModelCompact.contains(normalizedToken)
        }
    }
}
