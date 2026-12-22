package com.glassfinderpro.aakif

import java.util.Locale

/**
 * Pure, zero-hallucination offline compatibility & fast-sweep helpers for Spare Parts & Covers.
 *
 * Only surfaces saved verified relationships (exact cache, variant-safe alias match,
 * OEM/hardware-code resolution, or reverse-verified high-confidence twins), always validated
 * through [DisplayComboEngine.passesHardwareCompatibilityGate].
 */
object OfflinePartsEngine {

    private val REGION_OR_NETWORK_SUFFIX_REGEX = Regex(
        """(?i)(?:\((?:india|global|china|5g|4g|lte|nfc)[^)]*\)|\b(?:5g|4g|lte|global|india)\b)"""
    )
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun canonicalMatchSignature(rawModel: String): String {
        val norm = DisplayComboEngine.normalizeModelKey(rawModel)
        if (norm.isBlank()) return ""
        val stripped = norm
            .replace(REGION_OR_NETWORK_SUFFIX_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return DisplayComboParser.dedupComparisonKey(stripped.ifBlank { norm })
    }

    private fun entityMatchesPartType(entity: DisplayComboEntity, targetPart: SparePartType): Boolean {
        return SparePartType.fromStoredKey(entity.partType) == targetPart
    }

    /**
     * Checks whether [candidateModel] matches any of [queryKeys] safely without conflating
     * distinct sub-models (e.g., `Vivo V50` will NEVER match `Vivo V50e` or `Vivo V50 Pro`).
     */
    fun isVariantSafeModelMatch(queryModel: String, candidateModel: String): Boolean {
        val qNorm = DisplayComboEngine.normalizeModelKey(queryModel)
        val cNorm = DisplayComboEngine.normalizeModelKey(candidateModel)
        if (qNorm.length < 2 || cNorm.length < 2) return false
        if (qNorm == cNorm) return true
        val qDedup = DisplayComboParser.dedupComparisonKey(qNorm)
        val cDedup = DisplayComboParser.dedupComparisonKey(cNorm)
        if (qDedup.isNotEmpty() && qDedup == cDedup) return true
        val qSig = canonicalMatchSignature(qNorm)
        val cSig = canonicalMatchSignature(cNorm)
        return qSig.length >= 3 && qSig == cSig
    }

    /**
     * Looks up the best cached [DisplayComboEntity] for any candidate key (raw query + resolved
     * OEM hardware-code marketing name) using exact match first, then variant-safe alias match.
     */
    fun findBestCachedEntity(
        candidateQueries: List<String>,
        targetPart: SparePartType,
        savedEntities: List<DisplayComboEntity>
    ): DisplayComboEntity? {
        val cleanQueries = candidateQueries
            .map { DisplayComboEngine.normalizeModelKey(it) }
            .filter { it.length >= 2 }
            .distinct()
        if (cleanQueries.isEmpty() || savedEntities.isEmpty()) return null

        val partEntities = savedEntities
            .filter { entityMatchesPartType(it, targetPart) }
            .sortedByDescending { it.updatedAtMs }
        if (partEntities.isEmpty()) return null

        // 1. Exact cache key match
        for (q in cleanQueries) {
            val expectedKey = DisplayComboEngine.buildPartCacheKey(q, targetPart)
            partEntities.firstOrNull { it.cacheKey == expectedKey }?.let { return it }
        }

        // 2. Variant-safe alias match (e.g. "Vivo V50 5G" hitting cached "DISPLAY::VIVO V50")
        for (q in cleanQueries) {
            partEntities.firstOrNull { entity ->
                isVariantSafeModelMatch(q, entity.displayModel) ||
                    isVariantSafeModelMatch(q, entity.modelKey)
            }?.let { return it }
        }

        return null
    }

    private fun isTrustedTwinForReverseLookup(item: CompatibleComboModel): Boolean {
        if (item.confidence == ComboConfidence.SAME_CODE || item.confidence == ComboConfidence.DIRECT_FIT) {
            return true
        }
        val tier = item.tierTag?.trim().orEmpty()
        return tier.contains("2× verified", ignoreCase = true) ||
            tier.contains("direct", ignoreCase = true) ||
            tier.contains("same code", ignoreCase = true) ||
            item.hitCount >= 2
    }

    /**
     * Reconstructs an instant verified offline compatibility group when the user searches a twin
     * model (`iQOO Z7 Pro 5G`) that was previously verified inside another saved lookup
     * (`Vivo T2 Pro`) for the same [targetPart], filtering every candidate through
     * [DisplayComboEngine.passesHardwareCompatibilityGate].
     */
    fun buildReverseTwinOfflineResult(
        queryModel: String,
        candidateAliases: List<String>,
        targetPart: SparePartType,
        savedEntities: List<DisplayComboEntity>,
        deviceSpecs: Map<String, DeviceSpecEntity?>
    ): DisplayComboResult? {
        val queries = (listOf(queryModel) + candidateAliases)
            .map { DisplayComboEngine.normalizeModelKey(it) }
            .filter { it.length >= 2 }
            .distinct()
        if (queries.isEmpty() || savedEntities.isEmpty()) return null

        val primaryDisplay = DisplayComboEngine.normalizeModelKey(queryModel)
        val masterSpec = queries.firstNotNullOfOrNull { q ->
            deviceSpecs[DisplayComboEngine.normalizeModelKey(q)]
        }

        val matchingGroups = savedEntities
            .filter { entityMatchesPartType(it, targetPart) }
            .sortedByDescending { it.updatedAtMs }
            .mapNotNull { entity ->
                val parsed = DisplayComboEngine.entityToResult(entity, fromCache = true)
                val hitInModels = parsed.compatibleModels.firstOrNull { cand ->
                    isTrustedTwinForReverseLookup(cand) &&
                        queries.any { q -> isVariantSafeModelMatch(q, cand.name) }
                }
                if (hitInModels == null) return@mapNotNull null
                parsed to hitInModels
            }
        if (matchingGroups.isEmpty()) return null

        val sourceMasters = ArrayList<CompatibleComboModel>()
        val collectedSiblings = ArrayList<CompatibleComboModel>()
        val collectedCodes = ArrayList<String>()
        val collectedNotes = ArrayList<String>()
        var latestUpdatedMs = 0L
        var bestPanelSummary = ""

        for ((groupResult, matchedSelf) in matchingGroups) {
            if (groupResult.updatedAtMs > latestUpdatedMs) latestUpdatedMs = groupResult.updatedAtMs
            if (bestPanelSummary.isBlank() && groupResult.panelSummary.isNotBlank()) {
                bestPanelSummary = groupResult.panelSummary
            }
            collectedCodes.addAll(groupResult.partCodes)
            if (groupResult.notes.isNotBlank()) {
                collectedNotes.addAll(groupResult.notes.lineSequence().map { it.trim() }.filter { it.isNotBlank() })
            }
            val groupMasterName = groupResult.displayModel.trim()
            if (groupMasterName.length >= 2 && queries.none { isVariantSafeModelMatch(it, groupMasterName) }) {
                sourceMasters.add(
                    CompatibleComboModel(
                        name = groupMasterName,
                        confidence = if (matchedSelf.confidence == ComboConfidence.SAME_CODE) {
                            ComboConfidence.SAME_CODE
                        } else {
                            ComboConfidence.DIRECT_FIT
                        },
                        note = matchedSelf.note,
                        marketTag = matchedSelf.marketTag,
                        fitTag = matchedSelf.fitTag,
                        tierTag = matchedSelf.tierTag ?: "Direct",
                        hitCount = matchedSelf.hitCount.coerceAtLeast(2),
                        canonicalBrand = DisplayComboParser.canonicalBrandKey(groupMasterName),
                        crossBrandRelation = DisplayComboParser.resolveCrossBrandRelation(primaryDisplay, groupMasterName)
                    )
                )
            }
            groupResult.compatibleModels.forEach { sibling ->
                if (queries.none { isVariantSafeModelMatch(it, sibling.name) } &&
                    isTrustedTwinForReverseLookup(sibling)
                ) {
                    collectedSiblings.add(
                        sibling.copy(
                            crossBrandRelation = DisplayComboParser.resolveCrossBrandRelation(primaryDisplay, sibling.name)
                        )
                    )
                }
            }
        }

        val mergedModels = DisplayComboEngine.mergeCompatibleModelLists(
            existing = sourceMasters,
            incoming = collectedSiblings,
            incrementHitForSameRound = false
        ).filter { cand ->
            val candSpec = deviceSpecs[DisplayComboEngine.normalizeModelKey(cand.name)]
            DisplayComboEngine.passesHardwareCompatibilityGate(targetPart, masterSpec, candSpec)
        }

        if (mergedModels.isEmpty() && collectedCodes.isEmpty()) return null

        return DisplayComboResult(
            modelKey = primaryDisplay,
            displayModel = primaryDisplay,
            partType = ComboPartType.fromSparePart(targetPart),
            panelSummary = bestPanelSummary,
            compatibleModels = mergedModels,
            partCodes = collectedCodes.distinctBy { it.uppercase(Locale.US) }.take(12),
            notes = collectedNotes
                .filter { DisplayComboParser.isGenuineTechnicianNote(it, isCoverPart = targetPart.isCover) }
                .distinct()
                .take(2)
                .joinToString("\n"),
            rawExcerpt = "",
            sourceUrl = matchingGroups.first().first.sourceUrl,
            updatedAtMs = latestUpdatedMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
            fromCache = true,
            sparePart = targetPart,
            sweepMode = SweepMode.DEEP,
            promptsCompleted = matchingGroups.first().first.promptsCompleted,
            promptsTotal = matchingGroups.first().first.promptsTotal
        )
    }

    /**
     * Fast DOM completion check: once Google AI Mode's feedback bar is rendered (`hasBar`),
     * `ready` is true, and real answer text exists (`len > 40`), settle as soon as text stabilizes
     * or feedback bar persists for 2 ticks — cutting ~400-800ms off each step.
     */
    fun shouldFinishFromFeedbackBar(
        hasBar: Boolean,
        ready: Boolean,
        len: Int,
        lenStableTicks: Int,
        barStableTicks: Int
    ): Boolean {
        if (!hasBar || !ready || len <= 40) return false
        return lenStableTicks >= 2 || barStableTicks >= 2
    }
}
