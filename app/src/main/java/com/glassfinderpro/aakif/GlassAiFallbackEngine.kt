package com.glassfinderpro.aakif

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Pure Kotlin engine for the automatic 6-prompt Google AI Mode (`udm=50`) tempered glass
 * compatibility fallback triggered when the local Meibo / NE-Minute catalogs return no
 * shared glass models (either 0 groups or only `"No other shared models"`).
 *
 * Reuses the app's existing [AiModeWebViewPool], [DisplayComboEngine] DOM probe/extractor,
 * and [DisplayComboParser] extraction/deduplication pipeline with zero duplicate WebViews
 * and zero persistent Room history writes (in-memory session cache only).
 */
@Immutable
data class GlassAiFallbackState(
    val query: String = "",
    val isRunning: Boolean = false,
    val isPausedBlocked: Boolean = false,
    val blockReason: String = "",
    val showCaptchaSheet: Boolean = false,
    val currentStepIndex: Int = 0,
    val totalSteps: Int = GlassAiFallbackEngine.TOTAL_PROMPTS,
    val completedSteps: Int = 0,
    val roundSpecs: List<SweepRoundSpec> = emptyList(),
    val stepStatuses: List<SweepRoundStatus> = emptyList(),
    val stepGains: Map<Int, Int> = emptyMap(),
    val activeLaneProgress: Int = 0,
    val progress: Float = 0f,
    val statusText: String = "",
    val models: List<CompatibleComboModel> = emptyList(),
    val sources: List<String> = emptyList(),
    val hasCompleted: Boolean = false,
    val fromSessionCache: Boolean = false,
    val isOfflineBlocked: Boolean = false,
    val errorMessage: String? = null,
    val pausedAtIndex: Int = 0,
    val activeLookupUrl: String = "",
    val activeLaneIndex: Int = 0
) {
    val isVisible: Boolean
        get() = isRunning ||
            isPausedBlocked ||
            hasCompleted ||
            isOfflineBlocked ||
            models.isNotEmpty() ||
            !errorMessage.isNullOrBlank()
}

data class GlassAiFallbackCacheEntry(
    val query: String,
    val models: List<CompatibleComboModel>,
    val sources: List<String>,
    val roundSpecs: List<SweepRoundSpec>,
    val stepStatuses: List<SweepRoundStatus>,
    val stepGains: Map<Int, Int>,
    val completedSteps: Int,
    val cachedAtMs: Long = System.currentTimeMillis()
)

object GlassAiFallbackEngine {

    const val OWNER_TAG = "GLASS_FALLBACK"
    const val TOTAL_PROMPTS = 6
    private const val MAX_SESSION_CACHE_ENTRIES = 30
    private val MULTI_SPACE = Regex("\\s+")

    /**
     * Triggers fallback when local catalogs return no shared models at all — covering both
     * completely empty results AND single-model cards showing `"No other shared models"`.
     */
    fun shouldTriggerFallback(mergedGroups: List<MergedGlassGroup>): Boolean =
        mergedGroups.none { it.models.isNotEmpty() }

    fun sessionCacheKey(rawQuery: String): String =
        ExactModelMatcher.toCompactSearchKey(rawQuery)
            .ifBlank { DisplayComboEngine.normalizeModelKey(rawQuery) }

    fun buildGlassSpecHint(spec: DeviceSpec?, launchYear: Int? = null): String {
        val parts = ArrayList<String>(4)
        val inches = spec?.displayInches
        if (inches != null && inches > 4.0f) {
            parts.add(String.format(Locale.US, "%.2f inch", inches))
        }
        spec?.formattedEdgeLabel()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        spec?.formattedCutoutLabel()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        if (launchYear != null && launchYear >= 2024) {
            parts.add("$launchYear model")
        }
        return parts.joinToString(", ")
    }

    /**
     * Builds the 6 focused tempered glass compatibility prompts mirroring the proven
     * Display / Spare Parts AI Mode prompt ladder.
     */
    fun buildGlassFallbackRounds(
        model: String,
        specHint: String = ""
    ): List<SweepRoundSpec> {
        val clean = model.trim().replace(MULTI_SPACE, " ")
        val specClause = if (specHint.isNotBlank()) " ($specHint)" else ""
        return listOf(
            SweepRoundSpec(
                index = 0,
                label = "Matching List",
                prompt = "$clean$specClause tempered glass MATCHING MODELS without extra message send only list",
                defaultTierTag = "Direct"
            ),
            SweepRoundSpec(
                index = 1,
                label = "Clean List",
                prompt = "$clean compatible screen protector tempered glass phone models list only without extra message",
                defaultTierTag = "Direct"
            ),
            SweepRoundSpec(
                index = 2,
                label = "Same Size",
                prompt = "$clean tempered glass same screen size fitting models India list",
                defaultTierTag = "Direct"
            ),
            SweepRoundSpec(
                index = 3,
                label = "Cross-Brand",
                prompt = "$clean cross brand compatible tempered glass screen protector models list",
                defaultTierTag = "Universal"
            ),
            SweepRoundSpec(
                index = 4,
                label = "Universal Twins",
                prompt = "$clean tempered glass universal 11D OG ESD twin models list",
                defaultTierTag = "Universal"
            ),
            SweepRoundSpec(
                index = 5,
                label = "Display Panel",
                prompt = "$clean$specClause exact same screen size flat curved punch hole notch tempered glass compatible models list without extra message",
                defaultTierTag = "Verify Size"
            )
        )
    }

    fun formatCompactStepLabel(
        spec: SweepRoundSpec?,
        index: Int,
        status: SweepRoundStatus,
        gainedCount: Int = 0
    ): String {
        val stepNum = index + 1
        val baseLabel = when {
            spec == null -> "Step $stepNum"
            spec.label.equals("Display Panel", ignoreCase = true) -> "$stepNum Panel"
            else -> DisplayComboEngine.formatCompactStepPillLabel(spec, index, SweepRoundStatus.PENDING, 0)
        }
        return if (status == SweepRoundStatus.DONE_WITH_MODELS && gainedCount > 0) {
            "$baseLabel +$gainedCount"
        } else {
            baseLabel
        }
    }

    fun parseGlassRoundModels(
        payload: AiModeExtractionPayload,
        queryModel: String,
        sourceUrl: String,
        defaultTierTag: String?
    ): List<CompatibleComboModel> {
        val extracted = DisplayComboParser.extractComboResult(
            rawText = payload.text,
            queryModel = queryModel,
            partType = ComboPartType.DISPLAY_COMBO,
            sourceUrl = sourceUrl,
            bullets = payload.bullets,
            bulletItems = payload.bulletItems,
            defaultTierTag = defaultTierTag,
            isCoverPart = false
        ).compatibleModels

        val targetCompact = ExactModelMatcher.toCompactSearchKey(queryModel)
        return extracted.filter { model ->
            val candCompact = ExactModelMatcher.toCompactSearchKey(model.name)
            candCompact.isNotEmpty() && candCompact != targetCompact
        }.map { model ->
            val normalizedTier = when {
                defaultTierTag == "Verify Size" -> "Verify Size"
                model.tierTag.equals("Verify IC", ignoreCase = true) -> "Verify Size"
                else -> model.tierTag
            }
            model.copy(tierTag = normalizedTier)
        }
    }

    fun mergeGlassRoundModels(
        existing: List<CompatibleComboModel>,
        incoming: List<CompatibleComboModel>,
        masterModel: String
    ): List<CompatibleComboModel> {
        val targetCompact = ExactModelMatcher.toCompactSearchKey(masterModel)
        val merged = DisplayComboEngine.mergeCompatibleModelLists(
            existing = existing,
            incoming = incoming,
            incrementHitForSameRound = true
        ).filter { model ->
            val candCompact = ExactModelMatcher.toCompactSearchKey(model.name)
            candCompact.isNotEmpty() && candCompact != targetCompact
        }

        return merged.sortedWith(
            compareByDescending<CompatibleComboModel> { it.hitCount }
                .thenByDescending { tierPriority(it.tierTag) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
    }

    private fun tierPriority(tierTag: String?): Int = when (tierTag?.trim()?.lowercase(Locale.US)) {
        "2× verified" -> 4
        "direct" -> 3
        "universal" -> 2
        "verify size", "verify ic" -> 1
        else -> 1
    }

    fun formatCopyText(query: String, models: List<CompatibleComboModel>): String = buildString {
        appendLine("$query — Tempered Glass (Google Check)")
        if (models.isEmpty()) {
            append("No compatible models found")
        } else {
            models.forEachIndexed { idx, model ->
                val suffix = if (model.hitCount >= 2) " (${model.hitCount}×)" else ""
                append(model.name)
                append(suffix)
                if (idx < models.lastIndex) appendLine()
            }
        }
    }.trim()

    fun formatShareText(query: String, models: List<CompatibleComboModel>): String = buildString {
        appendLine("$query — Compatible Tempered Glass")
        appendLine("Source: Google Glass Check")
        appendLine()
        if (models.isEmpty()) {
            appendLine("No compatible models found.")
        } else {
            models.forEach { model ->
                val badge = if (model.hitCount >= 2) " [${model.hitCount}× verified]" else ""
                appendLine("• ${model.name}$badge")
            }
        }
        appendLine()
        append("— Glass Finder by AAKIF")
    }.trim()

    /**
     * In-memory LRU session cache (never written to Room / disk — history saving stays off).
     */
    private val sessionCacheLock = Any()
    private val sessionCache = object : LinkedHashMap<String, GlassAiFallbackCacheEntry>(
        MAX_SESSION_CACHE_ENTRIES,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, GlassAiFallbackCacheEntry>?
        ): Boolean = size > MAX_SESSION_CACHE_ENTRIES
    }

    fun getCachedSession(query: String): GlassAiFallbackCacheEntry? {
        val key = sessionCacheKey(query)
        if (key.isEmpty()) return null
        return synchronized(sessionCacheLock) { sessionCache[key] }
    }

    fun putCachedSession(entry: GlassAiFallbackCacheEntry) {
        val key = sessionCacheKey(entry.query)
        if (key.isEmpty() || entry.models.isEmpty()) return
        synchronized(sessionCacheLock) { sessionCache[key] = entry }
    }

    fun clearSessionCache() {
        synchronized(sessionCacheLock) { sessionCache.clear() }
    }

    /**
     * Runs the 6-prompt tempered glass sweep on lane 0 of the shared [AiModeWebViewPool],
     * streaming updated [GlassAiFallbackState] snapshots after each prompt completes.
     */
    suspend fun runFallbackSweep(
        context: Context,
        query: String,
        specHint: String,
        initialState: GlassAiFallbackState,
        startFromIndex: Int = 0,
        reuseCurrentPageFirst: Boolean = false,
        onStateUpdate: (GlassAiFallbackState) -> Unit,
        onCancelledExternal: () -> Unit
    ) {
        val roundSpecs = if (initialState.roundSpecs.size == TOTAL_PROMPTS && startFromIndex > 0) {
            initialState.roundSpecs
        } else {
            buildGlassFallbackRounds(query, specHint)
        }
        val statuses = if (startFromIndex > 0 && initialState.stepStatuses.size == roundSpecs.size) {
            initialState.stepStatuses.toMutableList()
        } else {
            MutableList(roundSpecs.size) { SweepRoundStatus.PENDING }
        }
        val gains = if (startFromIndex > 0) {
            initialState.stepGains.toMutableMap()
        } else {
            mutableMapOf()
        }
        var accumulatedModels = if (startFromIndex > 0) initialState.models else emptyList()
        var accumulatedSources = if (startFromIndex > 0) initialState.sources.toMutableList() else mutableListOf()
        var completedCount = startFromIndex.coerceIn(0, roundSpecs.size)
        var maxProgress = if (startFromIndex > 0) initialState.progress else 0.06f
        var lastCompletedHref = ""
        var lastCompletedSig = ""
        val laneIndex = 0

        AiModeWebViewPool.claimSweep(OWNER_TAG, onCancelledExternal)
        AiModeWebViewPool.dropToSingleLane()
        AiModeWebViewPool.setLaneInteractive(laneIndex, false)

        var state = initialState.copy(
            query = query,
            isRunning = true,
            isPausedBlocked = false,
            blockReason = "",
            showCaptchaSheet = false,
            isOfflineBlocked = false,
            errorMessage = null,
            fromSessionCache = false,
            hasCompleted = false,
            totalSteps = roundSpecs.size,
            completedSteps = completedCount,
            roundSpecs = roundSpecs,
            stepStatuses = statuses.toList(),
            stepGains = gains.toMap(),
            progress = maxProgress,
            activeLaneIndex = laneIndex,
            statusText = "Starting Google Glass Check..."
        )
        onStateUpdate(state)

        try {
            val wv = withContext(Dispatchers.Main.immediate) {
                if (AiModeWebViewPool.isPoolDestroyed()) null
                else runCatching { AiModeWebViewPool.acquireOrCreate(context, laneIndex) }.getOrNull()
            }
            if (wv == null) {
                onStateUpdate(
                    state.copy(
                        isRunning = false,
                        hasCompleted = false,
                        errorMessage = "Browser engine unavailable right now."
                    )
                )
                return
            }

            var handled = 0
            for (roundIdx in startFromIndex until roundSpecs.size) {
                if (!currentCoroutineContext().isActive || AiModeWebViewPool.isPoolDestroyed()) return
                if (!AiModeWebViewPool.isOwnedBy(OWNER_TAG)) return

                val spec = roundSpecs[roundIdx]
                if (handled > 0) {
                    delay(DisplayComboEngine.nextJitteredPacingDelayMs())
                    if (!currentCoroutineContext().isActive || !AiModeWebViewPool.isOwnedBy(OWNER_TAG)) return
                }
                val shouldReuseCurrent = reuseCurrentPageFirst && handled == 0
                handled++

                val url = DisplayComboEngine.buildSearchPromptUrl(spec.prompt)
                statuses[roundIdx] = SweepRoundStatus.RUNNING
                maxProgress = DisplayComboEngine.computeSmoothSweepProgress(
                    completedRounds = completedCount,
                    totalRounds = roundSpecs.size,
                    activeLaneProgress = 12,
                    previousProgress = maxProgress
                )
                state = state.copy(
                    currentStepIndex = roundIdx,
                    stepStatuses = statuses.toList(),
                    activeLaneProgress = 12,
                    progress = maxProgress,
                    activeLookupUrl = url,
                    statusText = "Step ${roundIdx + 1} of ${roundSpecs.size} • ${spec.label}"
                )
                onStateUpdate(state)

                var needsLoadUrl = true
                if (shouldReuseCurrent) {
                    val rawReuse = evaluateJsSuspended(wv, DisplayComboEngine.buildLightProbeJs())
                    val reuseProbe = withContext(Dispatchers.Default) {
                        DisplayComboEngine.parseProbePayload(rawReuse)
                    }
                    val currentHref = withContext(Dispatchers.Main.immediate) {
                        runCatching { wv.url.orEmpty().lowercase(Locale.US) }.getOrDefault("")
                    }
                    if (!reuseProbe.blocked && currentHref.contains("/search?") && !currentHref.contains("/sorry/")) {
                        needsLoadUrl = false
                    }
                }

                val prevHrefSnapshot = if (needsLoadUrl && handled > 1 && lastCompletedHref.isNotBlank()) {
                    lastCompletedHref
                } else {
                    ""
                }
                val prevSigSnapshot = if (needsLoadUrl) lastCompletedSig else ""

                if (needsLoadUrl) {
                    withContext(Dispatchers.Main.immediate) {
                        if (!AiModeWebViewPool.isPoolDestroyed()) {
                            runCatching { wv.loadUrl(url) }
                        }
                    }
                }

                val roundStart = System.currentTimeMillis()
                var lastLen = -1
                var lenStableTicks = 0
                var barStableTicks = 0
                var sawNavigationCommit = !needsLoadUrl || prevHrefSnapshot.isBlank()
                var lastExtractSig = ""
                var lastPayload: AiModeExtractionPayload? = null
                var hitBlock = false
                var blockReason = ""
                var lastProgressEmitMs = 0L

                delay(DisplayComboEngine.PROBE_INTERVAL_MS)
                while (currentCoroutineContext().isActive && !AiModeWebViewPool.isPoolDestroyed() && AiModeWebViewPool.isOwnedBy(OWNER_TAG)) {
                    val elapsed = (System.currentTimeMillis() - roundStart).coerceAtLeast(0L)
                    val laneProg = (12 + ((elapsed * 82L) / DisplayComboEngine.PER_PROMPT_TIMEOUT_MS).toInt()).coerceIn(12, 95)
                    if (elapsed - lastProgressEmitMs >= 300L) {
                        lastProgressEmitMs = elapsed
                        maxProgress = DisplayComboEngine.computeSmoothSweepProgress(
                            completedRounds = completedCount,
                            totalRounds = roundSpecs.size,
                            activeLaneProgress = laneProg,
                            previousProgress = maxProgress
                        )
                        state = state.copy(activeLaneProgress = laneProg, progress = maxProgress)
                        onStateUpdate(state)
                    }
                    if (elapsed >= DisplayComboEngine.PER_PROMPT_TIMEOUT_MS) break

                    val rawProbe = evaluateJsSuspended(wv, DisplayComboEngine.buildLightProbeJs())
                    if (!currentCoroutineContext().isActive) return
                    val probe = withContext(Dispatchers.Default) {
                        DisplayComboEngine.parseProbePayload(rawProbe)
                    }
                    if (probe.blocked) {
                        hitBlock = true
                        blockReason = probe.blockReason
                        break
                    }

                    if (!sawNavigationCommit) {
                        val hrefChanged = probe.href.isNotBlank() && probe.href != prevHrefSnapshot
                        val sigChanged = probe.sig.isNotBlank() && prevSigSnapshot.isNotBlank() && probe.sig != prevSigSnapshot
                        if ((probe.ready && (hrefChanged || sigChanged)) || elapsed >= 3_200L) {
                            sawNavigationCommit = true
                        } else {
                            delay(DisplayComboEngine.PROBE_INTERVAL_MS)
                            continue
                        }
                    }

                    if (probe.ready && probe.len > 0 && probe.len == lastLen) {
                        lenStableTicks++
                    } else {
                        lastLen = probe.len
                        lenStableTicks = if (probe.ready && probe.len > 0) 1 else 0
                    }
                    if (probe.hasBar) barStableTicks++ else barStableTicks = 0

                    val shouldExtractNow = probe.hasBar || probe.noData || (probe.ready && probe.len > 40 && lenStableTicks >= 2)
                    if (shouldExtractNow) {
                        val rawExtract = evaluateJsSuspended(wv, DisplayComboEngine.buildExtractionJs())
                        if (!currentCoroutineContext().isActive) return
                        val payload = withContext(Dispatchers.Default) {
                            DisplayComboEngine.parseJsPayloadDetailed(rawExtract)
                        }
                        if (payload.blocked) {
                            hitBlock = true
                            blockReason = payload.blockReason
                            break
                        }
                        val prevPayload = lastPayload
                        val hasUseful = payload.bullets.isNotEmpty() || payload.noDataMessage || payload.hasFeedbackBar || payload.text.length >= 40
                        val strictlyWeaker = prevPayload != null &&
                            prevPayload.bullets.isNotEmpty() &&
                            payload.bullets.isEmpty() &&
                            payload.text.length < prevPayload.text.length
                        if (hasUseful && !strictlyWeaker) {
                            lastPayload = payload
                        }
                        val barFinished = OfflinePartsEngine.shouldFinishFromFeedbackBar(
                            hasBar = probe.hasBar,
                            ready = probe.ready,
                            len = probe.len,
                            lenStableTicks = lenStableTicks,
                            barStableTicks = barStableTicks
                        )
                        val stableWithoutBar = elapsed >= 1_350L &&
                            lenStableTicks >= 3 &&
                            payload.bodySignature.isNotBlank() &&
                            payload.bodySignature == lastExtractSig &&
                            (payload.bullets.isNotEmpty() || (elapsed >= 3_000L && payload.text.length >= 80))
                        if (barFinished || payload.noDataMessage || stableWithoutBar) {
                            if (probe.href.isNotBlank()) lastCompletedHref = probe.href
                            if (probe.sig.isNotBlank()) lastCompletedSig = probe.sig
                            break
                        }
                        lastExtractSig = payload.bodySignature
                    }

                    delay(DisplayComboEngine.PROBE_INTERVAL_MS)
                }

                if (hitBlock) {
                    AiModeWebViewPool.markCaptchaTriggered()
                    statuses[roundIdx] = SweepRoundStatus.PAUSED_BLOCKED
                    onStateUpdate(
                        state.copy(
                            isRunning = false,
                            isPausedBlocked = true,
                            blockReason = blockReason,
                            pausedAtIndex = roundIdx,
                            showCaptchaSheet = true,
                            stepStatuses = statuses.toList(),
                            statusText = if (blockReason == "consent") {
                                "Accept Google consent to continue"
                            } else {
                                "Verify below to resume remaining steps"
                            }
                        )
                    )
                    return
                }

                if (!currentCoroutineContext().isActive || !AiModeWebViewPool.isOwnedBy(OWNER_TAG)) return

                if (lastPayload == null) {
                    val finalRaw = evaluateJsSuspended(wv, DisplayComboEngine.buildExtractionJs())
                    val finalPayload = withContext(Dispatchers.Default) {
                        DisplayComboEngine.parseJsPayloadDetailed(finalRaw)
                    }
                    if (finalPayload.bullets.isNotEmpty() || finalPayload.text.length >= 20) {
                        lastPayload = finalPayload
                    }
                }

                runCatching { AiModeWebViewPool.flushCookies() }

                val currentUrl = withContext(Dispatchers.Main.immediate) {
                    runCatching { wv.url ?: url }.getOrDefault(url)
                }
                val prevCount = accumulatedModels.size
                val roundPayload = lastPayload
                if (roundPayload != null) {
                    val parsed = withContext(Dispatchers.Default) {
                        parseGlassRoundModels(
                            payload = roundPayload,
                            queryModel = query,
                            sourceUrl = currentUrl,
                            defaultTierTag = spec.defaultTierTag
                        )
                    }
                    if (parsed.isNotEmpty()) {
                        accumulatedModels = withContext(Dispatchers.Default) {
                            mergeGlassRoundModels(accumulatedModels, parsed, query)
                        }
                    }
                    if (roundPayload.sources.isNotEmpty()) {
                        accumulatedSources = (accumulatedSources + roundPayload.sources).distinct().take(12).toMutableList()
                    }
                }
                val newlyAdded = (accumulatedModels.size - prevCount).coerceAtLeast(0)
                if (newlyAdded > 0) gains[roundIdx] = newlyAdded
                statuses[roundIdx] = if (newlyAdded > 0) {
                    SweepRoundStatus.DONE_WITH_MODELS
                } else {
                    SweepRoundStatus.DONE_EMPTY
                }
                completedCount++
                maxProgress = DisplayComboEngine.computeSmoothSweepProgress(
                    completedRounds = completedCount,
                    totalRounds = roundSpecs.size,
                    activeLaneProgress = 0,
                    previousProgress = maxProgress
                )
                state = state.copy(
                    completedSteps = completedCount,
                    stepStatuses = statuses.toList(),
                    stepGains = gains.toMap(),
                    models = accumulatedModels,
                    sources = accumulatedSources.toList(),
                    activeLaneProgress = 0,
                    progress = maxProgress,
                    statusText = if (completedCount < roundSpecs.size) {
                        "Found ${accumulatedModels.size} • Moving to step ${completedCount + 1}/${roundSpecs.size}"
                    } else {
                        "Completed • ${accumulatedModels.size} match${if (accumulatedModels.size == 1) "" else "es"}"
                    }
                )
                onStateUpdate(state)
            }

            if (accumulatedModels.isNotEmpty()) {
                putCachedSession(
                    GlassAiFallbackCacheEntry(
                        query = query,
                        models = accumulatedModels,
                        sources = accumulatedSources.toList(),
                        roundSpecs = roundSpecs,
                        stepStatuses = statuses.toList(),
                        stepGains = gains.toMap(),
                        completedSteps = completedCount
                    )
                )
            }
            onStateUpdate(
                state.copy(
                    isRunning = false,
                    hasCompleted = true,
                    progress = 1f,
                    activeLaneProgress = 100,
                    completedSteps = completedCount,
                    stepStatuses = statuses.toList(),
                    stepGains = gains.toMap(),
                    models = accumulatedModels,
                    sources = accumulatedSources.toList(),
                    statusText = if (accumulatedModels.isNotEmpty()) {
                        "Done • ${accumulatedModels.size} match${if (accumulatedModels.size == 1) "" else "es"}"
                    } else {
                        "Done • No extra compatible glass models found"
                    }
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            onStateUpdate(
                state.copy(
                    isRunning = false,
                    hasCompleted = accumulatedModels.isNotEmpty(),
                    errorMessage = "Google check interrupted. Tap Retry to continue."
                )
            )
        } finally {
            if (!state.isPausedBlocked) {
                AiModeWebViewPool.releaseSweep(OWNER_TAG)
            }
        }
    }
}
