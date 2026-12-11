package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

private const val AI_REPO_TAG = "AiResponseRepository"
private const val CATALOG_STAGE_TIMEOUT_MS = 8_500L
private const val DISPLAY_SPEC_TIMEOUT_SECONDS = 4L

private val SLASH_SPLIT_REGEX = Regex("""\s*[/|,;]+\s*""")
private val GLASS_NOISE_REGEX = Regex(
    """(?i)\b(tempered|glass|screen|protector|guard|full\s*glue|uv|5d|6d|9d|11d|21d|hd\s*clear|matte|privacy|anti[- ]?glare|anti[- ]?spy|esd|super\s*d|og|borderless|clear|black\s*border|curved\s*glass|ceramic)\b"""
)
private val DISPLAY_INCH_REGEX = Regex("""(?i)\b([567]\.\d{1,2})\s*(?:-?\s*inch(?:es)?|["”″])""")
private val CURVED_HINT_REGEX = Regex("""(?i)\b(curved|3d\s+curved|quad[- ]?curved|waterfall|edge\s+display|dual[- ]?edge)\b""")
private val DYNAMIC_ISLAND_REGEX = Regex("""(?i)\b(dynamic\s+island|pill[- ]?shaped\s+cutout|capsule\s+cutout)\b""")
private val WATERDROP_REGEX = Regex("""(?i)\b(waterdrop|dewdrop|v[- ]?notch|u[- ]?notch|teardrop|infinity[- ]?v|infinity[- ]?u|mini[- ]?drop)\b""")
private val PUNCH_HOLE_REGEX = Regex("""(?i)\b(punch[- ]?hole|hole[- ]?punch|infinity[- ]?o|dotdisplay|o[- ]?display|centered\s+punch|in[- ]?display\s+camera)\b""")
private val MULTI_SPACE_REGEX = Regex("""\s+""")

enum class AiModelPreference(
    val key: String,
    val shortLabel: String,
    val primaryModelId: String,
    val primaryDisplayName: String
) {
    AUTO(
        key = "auto",
        shortLabel = "Auto",
        primaryModelId = "glass-finder-4stage-auto",
        primaryDisplayName = "Glass Finder AI • 4-Stage Auto"
    ),
    FLASH_LITE(
        key = "flash_lite",
        shortLabel = "Fast",
        primaryModelId = "glass-finder-verified-twin",
        primaryDisplayName = "Glass Finder AI • Verified Twin Engine"
    ),
    FLASH(
        key = "flash",
        shortLabel = "Deep",
        primaryModelId = "glass-finder-dual-catalog",
        primaryDisplayName = "Glass Finder AI • Dual-Catalog Synthesizer"
    );

    companion object {
        fun fromKey(raw: String?): AiModelPreference =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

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
    val timestampMs: Long = System.currentTimeMillis()
)

private enum class DisplayCutoutType(val label: String) {
    PUNCH_HOLE("Punch-Hole"),
    WATERDROP("Waterdrop Notch"),
    DYNAMIC_ISLAND("Dynamic Island / Pill")
}

private data class DisplaySpecProfile(
    val inches: Double,
    val isCurved: Boolean,
    val cutout: DisplayCutoutType
) {
    fun formatSummary(): String {
        val edge = if (isCurved) "Curved" else "Flat"
        return String.format(Locale.US, "%.2f\" • %s • %s", inches, edge, cutout.label)
            .replace(".00\"", "\"")
    }
}

private data class DisplayGlassFamily(
    val inches: Double,
    val isCurved: Boolean,
    val cutout: DisplayCutoutType,
    val referenceModels: List<String>
)

/**
 * 4-Stage Keyless, Tokenless, Unlimited Tempered-Glass Compatibility Engine for Glass Finder by AAKIF.
 * Zero Firebase, Zero google-services.json, Zero API keys required.
 *
 * Stage 0: Brand Typo & Phonetic Auto-Correction (Shared in SmartQueryEngine)
 * Stage 1: Expanded Offline 160+ Twin-Model & Display-Group Database (assets/model_aliases.json)
 * Stage 2: Live Cross-Catalog AI Synthesizer (Parallel Meibo + NE-Minute)
 * Stage 3: Keyless Public Display-Spec Matcher (4s timeout + LruCache)
 * Stage 4: Helpful Local Fuzzy Model Matcher + 1-Tap Gemini/ChatGPT Prompt Fallback
 */
class AiResponseRepository(context: Context) {

    companion object {
        const val AI_NAME_VERIFIED_TWIN = "Glass Finder AI • Verified Twin Engine"
        const val AI_NAME_DUAL_CATALOG = "Glass Finder AI • Dual-Catalog Synthesizer"
        const val AI_NAME_DISPLAY_SPEC = "Glass Finder AI • Display Spec Matcher"
        const val AI_NAME_FUZZY_MATCHER = "Glass Finder AI • Fuzzy Model Matcher"

        private const val DISPLAY_MATCH_SUFFIX = " (Display Size Match • Verify Cutout)"

        // Verified glass-size reference families for Stage 3 keyless display-spec matching
        private val DISPLAY_GLASS_FAMILIES: List<DisplayGlassFamily> = listOf(
            DisplayGlassFamily(
                inches = 6.1,
                isCurved = false,
                cutout = DisplayCutoutType.DYNAMIC_ISLAND,
                referenceModels = listOf("iPhone 15", "iPhone 16", "iPhone 14 Pro", "iPhone 15 Pro")
            ),
            DisplayGlassFamily(
                inches = 6.1,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Samsung Galaxy S24", "Samsung Galaxy S23", "Google Pixel 8a", "Google Pixel 7a")
            ),
            DisplayGlassFamily(
                inches = 6.3,
                isCurved = false,
                cutout = DisplayCutoutType.DYNAMIC_ISLAND,
                referenceModels = listOf("iPhone 16 Pro", "iPhone 15 Pro")
            ),
            DisplayGlassFamily(
                inches = 6.36,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Xiaomi 14", "Xiaomi 15", "Google Pixel 9", "Motorola Edge 50 Neo")
            ),
            DisplayGlassFamily(
                inches = 6.43,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Samsung Galaxy A54", "Samsung Galaxy S23 FE", "Redmi Note 11", "OnePlus Nord CE 2")
            ),
            DisplayGlassFamily(
                inches = 6.5,
                isCurved = false,
                cutout = DisplayCutoutType.WATERDROP,
                referenceModels = listOf("Samsung Galaxy A15", "Samsung Galaxy A25", "Samsung Galaxy M15", "Samsung Galaxy A34")
            ),
            DisplayGlassFamily(
                inches = 6.55,
                isCurved = true,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Motorola Edge 40", "Motorola Edge 40 Neo", "Xiaomi 14 Civi", "Vivo V25 Pro")
            ),
            DisplayGlassFamily(
                inches = 6.56,
                isCurved = false,
                cutout = DisplayCutoutType.WATERDROP,
                referenceModels = listOf("Vivo T3 Lite", "iQOO Z9 Lite", "OPPO A38", "OPPO A18", "Realme Narzo N53")
            ),
            DisplayGlassFamily(
                inches = 6.56,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Tecno Spark 20", "Infinix Smart 8", "Infinix Hot 40i", "Itel P55")
            ),
            DisplayGlassFamily(
                inches = 6.6,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Tecno Spark 5 Pro", "Tecno Camon 15", "Infinix Hot 9", "Samsung Galaxy A55", "Samsung Galaxy A35")
            ),
            DisplayGlassFamily(
                inches = 6.6,
                isCurved = false,
                cutout = DisplayCutoutType.WATERDROP,
                referenceModels = listOf("Samsung Galaxy A14", "Samsung Galaxy M14", "Tecno Spark 8", "Infinix Hot 11")
            ),
            DisplayGlassFamily(
                inches = 6.67,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Redmi Note 13", "POCO X6 Neo", "Vivo T3", "iQOO Z9", "OnePlus Nord CE 4 Lite", "Realme P1")
            ),
            DisplayGlassFamily(
                inches = 6.67,
                isCurved = true,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Redmi Note 13 Pro+", "Motorola Edge 50 Fusion", "Realme 12 Pro", "Realme P1 Pro", "Lava Blaze Curve")
            ),
            DisplayGlassFamily(
                inches = 6.7,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Nothing Phone 2a", "CMF Phone 1", "OnePlus Nord CE 4", "OPPO K12", "Samsung Galaxy A56")
            ),
            DisplayGlassFamily(
                inches = 6.7,
                isCurved = false,
                cutout = DisplayCutoutType.DYNAMIC_ISLAND,
                referenceModels = listOf("iPhone 15 Plus", "iPhone 15 Pro Max", "iPhone 16 Plus", "iPhone 14 Pro Max")
            ),
            DisplayGlassFamily(
                inches = 6.7,
                isCurved = true,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Motorola Edge 50 Pro", "Realme 13 Pro", "OPPO Reno 12 Pro", "Honor 200")
            ),
            DisplayGlassFamily(
                inches = 6.74,
                isCurved = false,
                cutout = DisplayCutoutType.WATERDROP,
                referenceModels = listOf("Redmi 13C", "POCO C65", "Realme C53", "Realme Narzo N53", "Samsung Galaxy A05")
            ),
            DisplayGlassFamily(
                inches = 6.78,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Tecno Pova 6 Pro", "Tecno Camon 30", "Infinix Note 40", "Infinix GT 20 Pro", "Redmi 12", "POCO M6 Pro")
            ),
            DisplayGlassFamily(
                inches = 6.78,
                isCurved = true,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Vivo T2 Pro", "iQOO Z7 Pro", "Vivo V30", "Vivo V40", "OnePlus 12R", "Infinix Zero 30 5G")
            ),
            DisplayGlassFamily(
                inches = 6.8,
                isCurved = false,
                cutout = DisplayCutoutType.PUNCH_HOLE,
                referenceModels = listOf("Samsung Galaxy S24 Ultra", "Samsung Galaxy S25 Ultra", "Infinix Note 40x")
            ),
            DisplayGlassFamily(
                inches = 6.88,
                isCurved = false,
                cutout = DisplayCutoutType.WATERDROP,
                referenceModels = listOf("Redmi 14C", "POCO C75", "Redmi A4")
            )
        )
    }

    private val appContext = context.applicationContext
    private val weilitelRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }
    private val responseCache = object : LruCache<String, AiCompatibilityResponse>(64) {}
    private val displaySpecCache = object : LruCache<String, DisplaySpecProfile>(64) {}

    fun buildExternalAiPrompt(phoneModel: String): String {
        val norm = SmartQueryEngine.normalizeQueryForAi(phoneModel)
        val displayModel = norm.coreQuery.ifBlank { phoneModel.trim() }
        return "Find exact tempered glass matching phone models for: $displayModel. " +
            "Show only confirmed matching models in a bullet list. No explanations or extra text."
    }

    fun getCachedResponse(query: String, preference: AiModelPreference): AiCompatibilityResponse? {
        val key = cacheKey(query, preference)
        return responseCache.get(key)?.copy(fromCache = true)
    }

    fun clearCache() {
        responseCache.evictAll()
        displaySpecCache.evictAll()
    }

    private fun cacheKey(query: String, preference: AiModelPreference): String {
        val norm = SmartQueryEngine.normalizeQueryForAi(query)
        val alpha = SmartQueryEngine.normalizeAlphanumeric(norm.coreQuery.ifBlank { query })
        return "${preference.key}|$alpha"
    }

    private fun formatBulletList(models: List<String>): String =
        models.joinToString("\n") { "- $it" }

    /**
     * Executes the 4-stage free, keyless, tokenless compatibility pipeline.
     * Never throws a setup/API-key/google-services error.
     */
    suspend fun fetchCompatibilityResponse(
        phoneModel: String,
        preference: AiModelPreference,
        bypassCache: Boolean = false,
        onStageChanged: (stageAiName: String, stageSubtitle: String) -> Unit = { _, _ -> }
    ): AiCompatibilityResponse = withContext(Dispatchers.IO) {
        val rawInput = phoneModel.trim()
        val key = cacheKey(rawInput, preference)

        if (!bypassCache) {
            responseCache.get(key)?.let { cached ->
                return@withContext cached.copy(fromCache = true)
            }
        }

        val startMs = System.currentTimeMillis()

        // Stage 0: Brand Typo & Phonetic Auto-Correction + Asset Alias Hydration
        val normalized = SmartQueryEngine.normalizeQueryForAi(rawInput)
        val displayTarget = normalized.coreQuery.ifBlank { normalized.correctedQuery.ifBlank { rawInput } }
        SmartQueryEngine.ensureBundledAliasesLoaded(appContext)

        currentCoroutineContext().ensureActive()

        // Stage 1: Expanded Offline Twin-Model & Display-Group Database (160+ groups)
        onStageChanged(
            AI_NAME_VERIFIED_TWIN,
            "Scanning 160+ verified twin-display groups for \"$displayTarget\"..."
        )
        val stage1Models = lookupVerifiedTwins(rawInput, normalized)

        if (stage1Models.isNotEmpty() && preference != AiModelPreference.FLASH) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val resp = AiCompatibilityResponse(
                query = rawInput,
                normalizedQuery = displayTarget,
                respondingAiName = AI_NAME_VERIFIED_TWIN,
                respondingModelId = "verified-twin-db-v2",
                matchedModels = stage1Models,
                rawText = formatBulletList(stage1Models),
                latencyMs = latency,
                stageTag = "STAGE 1 • VERIFIED TWIN",
                wasTypoCorrected = normalized.wasTypoCorrected,
                isFuzzyFallback = false,
                fromCache = false
            )
            responseCache.put(key, resp)
            return@withContext resp
        }

        currentCoroutineContext().ensureActive()

        // Stage 2: Live Cross-Catalog AI Synthesizer (Parallel Meibo + NE-Minute)
        onStageChanged(
            AI_NAME_DUAL_CATALOG,
            "Synthesizing live matches across Meibo & NE-Minute for \"$displayTarget\"..."
        )
        val stage2Models = synthesizeFromDualCatalogs(displayTarget, bypassCache = bypassCache)

        if (stage2Models.isNotEmpty() || stage1Models.isNotEmpty()) {
            val mergedModels = mergeAndDeduplicateModels(
                primary = stage1Models,
                secondary = stage2Models,
                searchedModel = displayTarget,
                limit = 20
            )
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val aiName = if (stage2Models.isNotEmpty()) AI_NAME_DUAL_CATALOG else AI_NAME_VERIFIED_TWIN
            val stageTag = if (stage1Models.isNotEmpty() && stage2Models.isNotEmpty()) {
                "STAGE 1+2 • VERIFIED + LIVE"
            } else if (stage2Models.isNotEmpty()) {
                "STAGE 2 • DUAL CATALOG"
            } else {
                "STAGE 1 • VERIFIED TWIN"
            }
            val resp = AiCompatibilityResponse(
                query = rawInput,
                normalizedQuery = displayTarget,
                respondingAiName = aiName,
                respondingModelId = if (stage2Models.isNotEmpty()) "meibo+ne-minute-live" else "verified-twin-db-v2",
                matchedModels = mergedModels,
                rawText = formatBulletList(mergedModels),
                latencyMs = latency,
                stageTag = stageTag,
                wasTypoCorrected = normalized.wasTypoCorrected,
                isFuzzyFallback = false,
                fromCache = false
            )
            responseCache.put(key, resp)
            return@withContext resp
        }

        currentCoroutineContext().ensureActive()

        // Stage 3: Keyless Public Display-Spec Matcher (Zero API Key, 4s timeout + LruCache)
        onStageChanged(
            AI_NAME_DISPLAY_SPEC,
            "Checking public display specs (screen size & cutout) for \"$displayTarget\"..."
        )
        val specProfile = lookupPublicDisplaySpec(displayTarget)
        if (specProfile != null) {
            val displayMatches = matchDisplaySpecToGlassFamilies(specProfile, displayTarget)
            if (displayMatches.isNotEmpty()) {
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val resp = AiCompatibilityResponse(
                    query = rawInput,
                    normalizedQuery = displayTarget,
                    respondingAiName = AI_NAME_DISPLAY_SPEC,
                    respondingModelId = "public-spec-matcher",
                    matchedModels = displayMatches,
                    rawText = formatBulletList(displayMatches),
                    latencyMs = latency,
                    stageTag = "STAGE 3 • DISPLAY SPEC",
                    specSummary = specProfile.formatSummary(),
                    wasTypoCorrected = normalized.wasTypoCorrected,
                    isFuzzyFallback = false,
                    fromCache = false
                )
                responseCache.put(key, resp)
                return@withContext resp
            }
        }

        currentCoroutineContext().ensureActive()

        // Stage 4: Helpful Local Fuzzy Model Matcher (Never shows a setup or google-services error)
        onStageChanged(
            AI_NAME_FUZZY_MATCHER,
            "Finding closest local models for \"$displayTarget\"..."
        )
        val cachedSnapshotModels = try {
            weilitelRepository.loadProductsSnapshotFromDisk(appContext)
                .flatMap { it.mobiles }
        } catch (_: Throwable) {
            emptyList()
        }
        val fuzzyModels = SmartQueryEngine.findFuzzyLocalModels(
            rawQuery = displayTarget,
            extraCatalogModels = cachedSnapshotModels,
            limit = 8
        )
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val resp = AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = displayTarget,
            respondingAiName = AI_NAME_FUZZY_MATCHER,
            respondingModelId = "local-fuzzy-matcher",
            matchedModels = fuzzyModels,
            rawText = if (fuzzyModels.isNotEmpty()) formatBulletList(fuzzyModels) else "",
            latencyMs = latency,
            stageTag = "STAGE 4 • FUZZY MATCH",
            wasTypoCorrected = normalized.wasTypoCorrected,
            isFuzzyFallback = true,
            fromCache = false
        )
        if (fuzzyModels.isNotEmpty()) {
            responseCache.put(key, resp)
        }
        resp
    }

    private fun lookupVerifiedTwins(rawInput: String, normalized: NormalizedQueryResult): List<String> {
        val fromCore = SmartQueryEngine.getAliasGroupModels(normalized.coreQuery, limit = 16)
        if (fromCore.isNotEmpty()) return fromCore
        val fromCorrected = SmartQueryEngine.getAliasGroupModels(normalized.correctedQuery, limit = 16)
        if (fromCorrected.isNotEmpty()) return fromCorrected
        return SmartQueryEngine.getAliasGroupModels(rawInput, limit = 16)
    }

    /**
     * Stage 2: Runs Meibo and NE-Minute smart searches in parallel and synthesizes a clean,
     * ranked, deduplicated compatible phone model list.
     */
    private suspend fun synthesizeFromDualCatalogs(
        query: String,
        bypassCache: Boolean
    ): List<String> = coroutineScope {
        val meiboDeferred = async {
            withTimeoutOrNull(CATALOG_STAGE_TIMEOUT_MS) {
                try {
                    weilitelRepository.searchProductsSmart(
                        context = appContext,
                        categoryId = "",
                        keyword = query,
                        bypassCache = bypassCache
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(AI_REPO_TAG, "Stage 2 Meibo lookup skipped: ${t.message}")
                    null
                }
            }
        }

        val neMinuteDeferred = async {
            withTimeoutOrNull(CATALOG_STAGE_TIMEOUT_MS) {
                try {
                    neMinuteScraper.scrapeWithSmartFallback(
                        keyword = query,
                        bypassCache = bypassCache
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(AI_REPO_TAG, "Stage 2 NE-Minute lookup skipped: ${t.message}")
                    null
                }
            }
        }

        val meiboRes = meiboDeferred.await()
        val neMinuteRes = neMinuteDeferred.await()

        val scoreMap = LinkedHashMap<String, Pair<String, Int>>()
        val searchedAlpha = SmartQueryEngine.normalizeAlphanumeric(query)

        fun recordCandidate(rawModel: String, weight: Int) {
            val cleaned = cleanCatalogModelName(rawModel) ?: return
            val alpha = SmartQueryEngine.normalizeAlphanumeric(cleaned)
            if (alpha.length < 3 || alpha == searchedAlpha) return
            val existing = scoreMap[alpha]
            if (existing == null) {
                scoreMap[alpha] = cleaned to weight
            } else {
                // Prefer cleaner, slightly more descriptive casing and sum frequency weights
                val bestLabel = if (cleaned.length > existing.first.length && cleaned.length <= 36) cleaned else existing.first
                scoreMap[alpha] = bestLabel to (existing.second + weight)
            }
        }

        // Extract top Meibo matched products' compatible mobiles
        meiboRes?.items?.take(6)?.forEachIndexed { idx, product ->
            val rankWeight = (10 - idx).coerceAtLeast(3)
            if (product.mobiles.isNotEmpty()) {
                product.mobiles.forEach { mob ->
                    splitCatalogEntry(mob).forEach { part -> recordCandidate(part, rankWeight) }
                }
            } else {
                splitCatalogEntry(product.title).forEach { part -> recordCandidate(part, rankWeight - 1) }
            }
        }

        // Extract top NE-Minute matched items' compatible devices
        neMinuteRes?.items?.take(6)?.forEachIndexed { idx, item ->
            val rankWeight = (10 - idx).coerceAtLeast(3)
            val devices = if (item.deviceGroups.isNotEmpty()) {
                item.deviceGroups.flatMap { it.devices }
            } else {
                item.compatibleDevices
            }
            devices.forEach { dev ->
                splitCatalogEntry(dev).forEach { part -> recordCandidate(part, rankWeight + 1) }
            }
        }

        scoreMap.values
            .sortedByDescending { (label, freqScore) ->
                freqScore * 10 + (SmartQueryEngine.fuzzyScore(query, label) * 15.0).toInt()
            }
            .map { it.first }
            .take(18)
    }

    private fun splitCatalogEntry(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(SLASH_SPLIT_REGEX).map { it.trim() }.filter { it.length >= 2 }
    }

    private fun cleanCatalogModelName(raw: String): String? {
        val noGlassNoise = GLASS_NOISE_REGEX.replace(raw, " ")
        val typoFixed = SmartQueryEngine.normalizeBrandTypos(noGlassNoise)
        val cleaned = MULTI_SPACE_REGEX.replace(typoFixed, " ")
            .trim()
            .trim('-', '•', '*', ':', '.', '(', ')')
        if (cleaned.length < 3 || cleaned.length > 42) return null
        // Must contain at least one letter and should not be pure model code noise like "6.67"
        if (!cleaned.any { it.isLetter() }) return null
        val lower = cleaned.lowercase(Locale.ROOT)
        if (lower.startsWith("model code") || lower.startsWith("special glue") || lower == "general") {
            return null
        }
        return SmartQueryEngine.formatDisplayModel(cleaned)
    }

    private fun mergeAndDeduplicateModels(
        primary: List<String>,
        secondary: List<String>,
        searchedModel: String,
        limit: Int
    ): List<String> {
        val out = ArrayList<String>(limit)
        val seen = HashSet<String>()
        val searchedAlpha = SmartQueryEngine.normalizeAlphanumeric(searchedModel)

        fun addIfNew(model: String) {
            if (out.size >= limit) return
            val alpha = SmartQueryEngine.normalizeAlphanumeric(model)
            if (alpha.length >= 2 && alpha != searchedAlpha && seen.add(alpha)) {
                out.add(model)
            }
        }

        primary.forEach(::addIfNew)
        secondary.forEach(::addIfNew)
        return out
    }

    /**
     * Stage 3: Keyless public display-spec lookup (Wikipedia MediaWiki API + GSMArena public search).
     * Strict 4s timeout, cached in LruCache, zero API keys required.
     */
    private suspend fun lookupPublicDisplaySpec(query: String): DisplaySpecProfile? {
        val cacheKey = SmartQueryEngine.normalizeAlphanumeric(query)
        if (cacheKey.length < 3) return null
        displaySpecCache.get(cacheKey)?.let { return it }

        val client = NetworkHelper.createShortTimeoutClient(timeoutSeconds = DISPLAY_SPEC_TIMEOUT_SECONDS)

        // Attempt 3A: Keyless Wikipedia MediaWiki API (fast, reliable JSON, zero key)
        val wikiSpec = fetchDisplaySpecFromWikipedia(client, query)
        if (wikiSpec != null) {
            displaySpecCache.put(cacheKey, wikiSpec)
            return wikiSpec
        }

        currentCoroutineContext().ensureActive()

        // Attempt 3B: Keyless public GSMArena quick search HTML (Jsoup)
        val gsmSpec = fetchDisplaySpecFromGsmArena(client, query)
        if (gsmSpec != null) {
            displaySpecCache.put(cacheKey, gsmSpec)
            return gsmSpec
        }

        return null
    }

    private fun fetchDisplaySpecFromWikipedia(
        client: okhttp3.OkHttpClient,
        query: String
    ): DisplaySpecProfile? {
        return try {
            val encodedSearch = URLEncoder.encode("$query smartphone display", "UTF-8")
            val searchUrl =
                "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encodedSearch&format=json&srlimit=2"
            val searchReq = Request.Builder()
                .url(searchUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "GlassFinder-Android/3.6 (https://github.com/princemdaakif/GLASS-FINDER-PRO)")
                .build()

            val pageTitle = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                val arr = JSONObject(body).optJSONObject("query")?.optJSONArray("search") ?: return null
                if (arr.length() == 0) return null
                val firstTitle = arr.optJSONObject(0)?.optString("title", "").orEmpty()
                val snippet = arr.optJSONObject(0)?.optString("snippet", "").orEmpty()
                // Quick check from search snippet first
                parseSpecFromText(snippet)?.let { return it }
                firstTitle
            }

            if (pageTitle.isBlank()) return null
            // Verify title actually resembles the queried device
            if (SmartQueryEngine.fuzzyScore(query, pageTitle) < 0.30) return null

            val encodedTitle = URLEncoder.encode(pageTitle, "UTF-8")
            val extractUrl =
                "https://en.wikipedia.org/w/api.php?action=query&titles=$encodedTitle&prop=extracts&exintro=1&explaintext=1&format=json"
            val extractReq = Request.Builder()
                .url(extractUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "GlassFinder-Android/3.6 (https://github.com/princemdaakif/GLASS-FINDER-PRO)")
                .build()

            client.newCall(extractReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return null
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val pageObj = pages.optJSONObject(keys.next()) ?: continue
                    val extract = pageObj.optString("extract", "")
                    parseSpecFromText(extract)?.let { return it }
                }
                null
            }
        } catch (t: Throwable) {
            Log.d(AI_REPO_TAG, "Wikipedia display spec lookup skipped: ${t.message}")
            null
        }
    }

    private fun fetchDisplaySpecFromGsmArena(
        client: okhttp3.OkHttpClient,
        query: String
    ): DisplaySpecProfile? {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "https://www.gsmarena.com/res.php3?sSearch=$encoded"
            val searchReq = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Accept", "text/html")
                .build()

            val detailHref = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null
                val doc = Jsoup.parse(html)
                val links = doc.select("div.makers ul li a")
                var bestHref: String? = null
                var bestScore = 0.0
                for (a in links.take(6)) {
                    val name = a.text().trim()
                    val score = SmartQueryEngine.fuzzyScore(query, name)
                    if (score > bestScore) {
                        bestScore = score
                        bestHref = a.attr("href")
                    }
                }
                if (bestScore >= 0.45) bestHref else null
            } ?: return null

            val detailUrl = if (detailHref.startsWith("http")) {
                detailHref
            } else {
                "https://www.gsmarena.com/${detailHref.trimStart('/')}"
            }
            val detailReq = Request.Builder()
                .url(detailUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Accept", "text/html")
                .build()

            client.newCall(detailReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null
                val doc = Jsoup.parse(html)
                val sizeText = doc.selectFirst("[data-spec=displaysize]")?.text().orEmpty()
                val typeText = doc.selectFirst("[data-spec=displaytype]")?.text().orEmpty()
                val bodyText = "$sizeText $typeText ${doc.title()}"
                parseSpecFromText(bodyText)
            }
        } catch (t: Throwable) {
            Log.d(AI_REPO_TAG, "GSMArena display spec lookup skipped: ${t.message}")
            null
        }
    }

    private fun parseSpecFromText(text: String): DisplaySpecProfile? {
        if (text.isBlank()) return null
        val inchMatch = DISPLAY_INCH_REGEX.find(text) ?: return null
        val inches = inchMatch.groupValues[1].toDoubleOrNull() ?: return null
        if (inches < 5.0 || inches > 7.4) return null

        val isCurved = CURVED_HINT_REGEX.containsMatchIn(text)
        val cutout = when {
            DYNAMIC_ISLAND_REGEX.containsMatchIn(text) -> DisplayCutoutType.DYNAMIC_ISLAND
            WATERDROP_REGEX.containsMatchIn(text) -> DisplayCutoutType.WATERDROP
            PUNCH_HOLE_REGEX.containsMatchIn(text) -> DisplayCutoutType.PUNCH_HOLE
            else -> DisplayCutoutType.PUNCH_HOLE
        }
        return DisplaySpecProfile(inches = inches, isCurved = isCurved, cutout = cutout)
    }

    private fun matchDisplaySpecToGlassFamilies(
        spec: DisplaySpecProfile,
        searchedModel: String
    ): List<String> {
        val searchedAlpha = SmartQueryEngine.normalizeAlphanumeric(searchedModel)
        val rankedFamilies = DISPLAY_GLASS_FAMILIES
            .map { family ->
                val sizeDiff = abs(family.inches - spec.inches)
                val curvePenalty = if (family.isCurved == spec.isCurved) 0.0 else 0.35
                val cutoutPenalty = if (family.cutout == spec.cutout) 0.0 else 0.15
                family to (sizeDiff + curvePenalty + cutoutPenalty)
            }
            .filter { it.second <= 0.18 }
            .sortedBy { it.second }

        val result = ArrayList<String>(8)
        val seen = HashSet<String>()
        for ((family, _) in rankedFamilies.take(2)) {
            for (model in family.referenceModels) {
                val alpha = SmartQueryEngine.normalizeAlphanumeric(model)
                if (alpha != searchedAlpha && seen.add(alpha)) {
                    result.add("$model$DISPLAY_MATCH_SUFFIX")
                    if (result.size >= 8) break
                }
            }
            if (result.size >= 8) break
        }
        return result
    }
}
