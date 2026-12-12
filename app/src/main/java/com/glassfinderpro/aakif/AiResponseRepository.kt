package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val AI_REPO_TAG = "AiResponseRepository"
private const val CATALOG_SOURCE_TIMEOUT_MS = 3_500L
private const val RETAIL_WEB_TIMEOUT_MS = 3_500L
private const val ONLINE_AI_TIMEOUT_MS = 5_000L
private const val RETAIL_BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private const val POLLINATIONS_POST_URL = "https://text.pollinations.ai/"
private const val POLLINATIONS_GET_BASE_URL = "https://text.pollinations.ai/"
private const val KILO_CHAT_COMPLETIONS_URL = "https://api.kilo.ai/api/gateway/chat/completions"
private const val GROQ_CHAT_COMPLETIONS_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val OPENROUTER_CHAT_COMPLETIONS_URL = "https://openrouter.ai/api/v1/chat/completions"
private const val GEMINI_API_BASE_URL =
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key="

private const val ONLINE_AI_SYSTEM_PROMPT =
    "You are a mobile tempered glass compatibility expert. Only output confirmed identical screen-size and cutout twin phone models as a plain bullet list (- Brand Model). If no other phone shares the exact same front glass dimensions and camera notch/cutout, reply ONLY with: NONE. Never guess or mix different screen sizes (such as M01 5.7\" vs M01s 6.2\")."

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private val SLASH_SPLIT_REGEX = Regex("""\s*[/|,;、+]+\s*""")
private val GLASS_NOISE_REGEX = Regex(
    """(?i)\b(tempered|glass|screen|protector|guard|full\s*glue|uv|5d|6d|9d|11d|21d|hd\s*clear|matte|privacy|anti[- ]?glare|anti[- ]?spy|esd|super\s*d|og|borderless|clear|black\s*border|curved\s*glass|ceramic|0\.\d+\s*mm)\b"""
)
private val BULLET_PREFIX_REGEX = Regex("""^\s*(?:[-*•▪▸‣]+|\d+[.)])\s*""")
private val MARKDOWN_WRAPPER_REGEX = Regex("""[*_`]+""")
private val NONE_REPLY_REGEX = Regex("""(?i)^\s*(?:none|no\s+match(?:es)?|no\s+confirmed|n/a|null|nothing|unique)\b""")
private val MULTI_SPACE_REGEX = Regex("""\s+""")
private val RETAIL_PHONE_MENTION_REGEX = Regex(
    """(?i)\b((?:Nothing\s+Phone|Nothing\s+CMF\s+Phone|CMF\s+Phone|Samsung\s+Galaxy\s+Tab|Galaxy\s+Tab|Samsung\s+Galaxy|Galaxy|Redmi\s+Note|Redmi\s+Pad|Redmi|POCO\s+Pad|POCO|Xiaomi\s+Pad|Xiaomi|OnePlus\s+Nord|OnePlus\s+Pad|OnePlus|Realme\s+Narzo|Realme\s+Pad|Realme|OPPO\s+Reno|OPPO\s+Find|OPPO\s+Pad|OPPO|Vivo\s+Pad|Vivo|iQOO|Motorola\s+Edge|Moto|Tecno\s+Spark|Tecno\s+Camon|Tecno\s+Pova|Tecno|Infinix\s+Hot|Infinix\s+Note|Infinix\s+Smart|Infinix\s+Zero|Infinix|Itel|Honor\s+Pad|Honor|Huawei\s+MatePad|Huawei|Lenovo\s+Tab|iPad\s+Pro|iPad\s+Air|iPad\s+Mini|iPad|iPhone|Google\s+Pixel|Pixel|Lava|Nokia)\s+[A-Za-z0-9][A-Za-z0-9\+\-\.]*(?:\s+(?:Pro\s*Max|Pro\+|Pro\s*Plus|Pro|Ultra|Plus|Lite|Neo|Mini|Max|Air|Prime|Turbo|Play|Smart|Power|Edge|Fusion|Core|Active|FE\+|FE|SE|GT|CE|Go|Tablet|5G|4G|\(202[0-6]\)|[0-9]{1,2}(?:\.[0-9])?|[0-9]{1,3}[A-Za-z]?)){0,3})\b"""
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
        primaryModelId = "glass-finder-consensus-ai",
        primaryDisplayName = "Glass Finder AI • Strict Consensus + Online AI"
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
        primaryDisplayName = "Glass Finder AI • Dual-Catalog + Online AI"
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
    val sourceTag: String = "Verified",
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

private data class OnlineAiQueryResult(
    val models: List<String>,
    val respondingAiName: String,
    val modelId: String,
    val confirmedNone: Boolean
)

/**
 * Strict, Zero-Hallucination Tempered-Glass Compatibility Engine for Glass Finder by AAKIF:
 * - Zero API keys, zero tokens, and zero accounts required out of the box.
 * - Strict whole-model & suffix isolation (`M01` != `M01s`, `T5` != `T5x`/`T5 Pro`, `A10` != `A10s`,
 *   `Note 13` != `Note 13 Pro`) — zero loose fuzzy guessing fallback.
 * - Priority Layers:
 *   1. Exact Verified Factory Molds (Meibo + NE-Minute ground truth)
 *   2. GSMArena Official "Versions" / "Known as" + Strict Physical Dimension Matches
 *   3. Audited Verified Twin Groups (`assets/model_aliases.json`) + Multi-Listing Web Consensus
 *   4. Free Keyless Online AI Cascade (Pollinations AI `openai`/`deepseek` -> Kilo Free Router `kilo-auto/free`,
 *      plus optional user-provided API key override in Settings) strictly gated by GSMArena Physical Guardrail
 *      (<= 0.04" diagonal, <= 0.25mm H/W, exact Flat/Curved & suffix isolation)
 *   5. Honest "EXACT MODEL ONLY • NO SHARED TWIN" state when no confirmed twin exists.
 */
class AiResponseRepository(context: Context) {

    companion object {
        const val AI_NAME_THREE_SOURCE_FUSION = "Glass Finder AI • 3-Source Fusion Engine"
        const val AI_NAME_VERIFIED_TWIN = "Glass Finder AI • Verified Twin Engine"
        const val AI_NAME_DUAL_CATALOG = "Glass Finder AI • Dual-Catalog Synthesizer"
        const val AI_NAME_POLLINATIONS = "Online AI • GPT / DeepSeek (Keyless)"
        const val AI_NAME_KILO_ROUTER = "Online AI • Kilo Free Router"
        const val AI_NAME_EXACT_FIT = "Glass Finder AI • Exact Fit Lock"
        const val STAGE_EXACT_FIT_ONLY = "EXACT MODEL ONLY • NO SHARED TWIN"

        fun buildExactFitOnlyHint(modelName: String, heroSpec: DeviceSpecEntity?): String {
            val cleanModel = modelName.trim().ifBlank { "this device" }
            val sizeTag = heroSpec?.takeIf { it.displayInches > 4.0 }?.let {
                val formatted = String.format(Locale.US, "%.2f\"", it.displayInches)
                    .replace(".00\"", "\"")
                    .replace(Regex("""(\.\d)0"$"""), "$1\"")
                " ($formatted)"
            }.orEmpty()

            val shortName = cleanModel
                .replace(Regex("""(?i)\bSamsung\s+Galaxy\s+"""), "Samsung ")
                .trim()
            val lower = cleanModel.lowercase(Locale.ROOT)
            val cautionSuffix = when {
                lower.endsWith(" m01") || lower == "m01" ->
                    " — do not substitute M01s (6.2\") or M01 Core (5.3\")."
                lower.endsWith(" a10") || lower == "a10" ->
                    " — do not substitute A10s or A10e."
                lower.endsWith(" t5") || lower == "t5" ->
                    " — do not substitute T5x or T5 Pro."
                lower.contains("note 13") && !lower.contains("pro") && !lower.contains("plus") ->
                    " — do not substitute Note 13 Pro or Note 13 Pro+."
                else ->
                    " — do not substitute different suffix variants (Pro / s / x / Lite)."
            }
            return "No confirmed shared glass twin found for $cleanModel$sizeTag. Use dedicated $shortName tempered glass$cautionSuffix"
        }
    }

    private val appContext = context.applicationContext
    private val weilitelRepository by lazy { WeilitelRepository() }
    private val neMinuteScraper by lazy { NEMinuteScraper(appContext) }
    private val gsmArenaRepository by lazy { GsmArenaRepository.getInstance(appContext) }
    private val themePreferences by lazy { ThemePreferences(appContext) }

    /** Dedicated 5000ms client sharing the app's connection pool for Online AI calls. */
    private val onlineAiClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .connectTimeout(ONLINE_AI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(ONLINE_AI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(ONLINE_AI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val responseCache = object : LruCache<String, AiCompatibilityResponse>(64) {}
    private val retailConsensusCache = object : LruCache<String, List<String>>(64) {}
    private val onlineAiCache = object : LruCache<String, OnlineAiQueryResult>(64) {}

    fun buildExternalAiPrompt(phoneModel: String): String {
        val norm = SmartQueryEngine.normalizeQueryForAi(phoneModel)
        val displayModel = norm.coreQuery.ifBlank { phoneModel.trim() }
        return "Find exact tempered glass matching phone models for: $displayModel. " +
            "Show only confirmed identical screen-size and cutout twin models in a bullet list. " +
            "If no shared twin exists, reply NONE. Never mix different variants or screen sizes."
    }

    fun getCachedResponse(query: String, preference: AiModelPreference): AiCompatibilityResponse? {
        val key = cacheKey(query, preference)
        return responseCache.get(key)?.copy(fromCache = true)
    }

    fun clearCache() {
        responseCache.evictAll()
        retailConsensusCache.evictAll()
        onlineAiCache.evictAll()
    }

    private fun cacheKey(query: String, preference: AiModelPreference): String {
        val norm = SmartQueryEngine.normalizeQueryForAi(query)
        val key = SmartQueryEngine.normalizeModelKeyForMatch(norm.coreQuery.ifBlank { query })
        return "${preference.key}|$key"
    }

    private fun formatBulletList(models: List<String>): String =
        models.joinToString("\n") { "- $it" }

    private data class ConsensusFusionBundle(
        val heroSpec: DeviceSpecEntity?,
        val gsmCompatibleSpecs: List<DeviceSpecEntity>,
        val dualCatalogModels: List<String>,
        val webRetailModels: List<String>
    )

    /**
     * Executes the strict multi-source compatibility pipeline:
     * 1. Verified Factory Molds (Meibo + NE-Minute)
     * 2. GSMArena official "Versions" / "Known as" + strict Room dimension matches
     * 3. Audited Verified Twin Groups (`assets/model_aliases.json`) + multi-listing Web Consensus
     * 4. When Meibo + NE-Minute (and verified sources) find no twins -> Keyless Online AI Cascade
     *    (Pollinations AI `openai`/`deepseek` -> Kilo Free Router `kilo-auto/free`, with optional
     *    Settings API key override) gated by Mandatory GSMArena Physical Guardrail.
     * 5. If still no confirmed twin -> Honest Exact Fit Only state (zero fuzzy guessing).
     */
    suspend fun fetchCompatibilityResponse(
        phoneModel: String,
        preference: AiModelPreference,
        bypassCache: Boolean = false,
        preferredGsmArenaUrl: String? = null,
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

        // Stage 0: Brand Typo, Chinese Label & Suffix Normalization + Alias Hydration
        val normalized = SmartQueryEngine.normalizeQueryForAi(rawInput)
        val displayTarget = normalized.coreQuery.ifBlank { normalized.correctedQuery.ifBlank { rawInput } }
        SmartQueryEngine.ensureBundledAliasesLoaded(appContext)

        currentCoroutineContext().ensureActive()

        onStageChanged(
            "Glass Finder AI",
            "Checking factory molds, live GSMArena specs & verified twins for \"$displayTarget\"..."
        )

        // Audited Offline Verified Twins (0ms)
        val rawStage1Twins = lookupVerifiedTwins(rawInput, normalized)

        // Run live GSMArena spec lookup + Meibo + NE-Minute + Web Retail concurrently
        val fusionBundle = coroutineScope {
            val gsmSpecDeferred = async {
                gsmArenaRepository.getDeviceSpec(
                    query = displayTarget,
                    preferredDetailUrl = preferredGsmArenaUrl,
                    forceRefresh = bypassCache
                )
            }
            val shouldRunLiveSources = preference != AiModelPreference.FLASH_LITE || rawStage1Twins.isEmpty()
            val dualCatalogDeferred = async {
                if (shouldRunLiveSources) {
                    synthesizeFromDualCatalogsStrict(
                        searchedModel = displayTarget,
                        verifiedTwins = rawStage1Twins,
                        bypassCache = bypassCache
                    )
                } else {
                    emptyList()
                }
            }
            val webRetailDeferred = async {
                if (shouldRunLiveSources) {
                    fetchWebRetailConsensus(
                        searchedModel = displayTarget,
                        bypassCache = bypassCache
                    )
                } else {
                    emptyList()
                }
            }

            val heroSpec = gsmSpecDeferred.await()
            val gsmCompatibleSpecs = if (heroSpec != null) {
                gsmArenaRepository.findCompatibleSpecs(heroSpec)
            } else {
                emptyList()
            }
            val initialCatalogModels = dualCatalogDeferred.await()
            val liveRebrands = heroSpec?.knownAsList().orEmpty()
            val dualCatalogModels = if (initialCatalogModels.isEmpty() && shouldRunLiveSources && liveRebrands.isNotEmpty()) {
                synthesizeFromDualCatalogsStrict(
                    searchedModel = displayTarget,
                    verifiedTwins = (rawStage1Twins + liveRebrands).distinct(),
                    bypassCache = bypassCache
                )
            } else {
                initialCatalogModels
            }
            val webRetailModels = webRetailDeferred.await()
            ConsensusFusionBundle(
                heroSpec = heroSpec,
                gsmCompatibleSpecs = gsmCompatibleSpecs,
                dualCatalogModels = dualCatalogModels,
                webRetailModels = webRetailModels
            )
        }

        currentCoroutineContext().ensureActive()

        val heroSpec = fusionBundle.heroSpec
        val effectiveHeroModel = heroSpec?.model?.ifBlank { displayTarget } ?: displayTarget
        val gsmCompatibleSpecs = fusionBundle.gsmCompatibleSpecs

        // Apply Strict Physical Dimension & Screen Profile Lock against heroSpec across ALL sources
        val validatedCatalogModels = filterModelsByPhysicalLock(
            models = fusionBundle.dualCatalogModels,
            heroSpec = heroSpec,
            allowSameDisplayFactoryMold = true
        )
        val validatedTwins = filterModelsByPhysicalLock(
            models = rawStage1Twins,
            heroSpec = heroSpec,
            allowSameDisplayFactoryMold = true
        )
        val validatedRetailModels = filterModelsByPhysicalLock(
            models = fusionBundle.webRetailModels,
            heroSpec = heroSpec,
            allowSameDisplayFactoryMold = false
        )
        val gsmModelNames = gsmCompatibleSpecs
            .map { it.model }
            .filterNot { SmartQueryEngine.areExactSameModel(effectiveHeroModel, it) }

        val excludedKeys = heroSpec?.excludedModelKeys().orEmpty()

        // Run Free Keyless Online AI Cascade whenever Meibo + NE-Minute do not contain the model
        // (and no confirmed twins were found in GSMArena/aliases)
        var onlineAiResult: OnlineAiQueryResult? = null
        var validatedOnlineAiModels: List<String> = emptyList()

        val hasCatalogOrVerifiedTwins = validatedCatalogModels.isNotEmpty() ||
            gsmModelNames.isNotEmpty() ||
            validatedTwins.isNotEmpty()

        if (!hasCatalogOrVerifiedTwins) {
            onStageChanged(
                AI_NAME_POLLINATIONS,
                "Querying keyless Online AI & verifying GSMArena dimensions for \"$effectiveHeroModel\"..."
            )
            onlineAiResult = queryOnlineAiCascade(
                searchedModel = effectiveHeroModel,
                bypassCache = bypassCache,
                onStageChanged = onStageChanged
            )
            if (onlineAiResult != null && onlineAiResult.models.isNotEmpty()) {
                validatedOnlineAiModels = filterOnlineAiWithPhysicalGuardrail(
                    candidates = onlineAiResult.models,
                    searchedModel = effectiveHeroModel,
                    heroSpec = heroSpec
                )
            }
        }

        currentCoroutineContext().ensureActive()

        val allMergedNames = mergeConsensusModels(
            orderedLayers = listOf(
                validatedCatalogModels,
                gsmModelNames,
                validatedTwins,
                validatedOnlineAiModels,
                validatedRetailModels
            ),
            searchedModel = effectiveHeroModel,
            limit = 20
        )
        val filteredNames = allMergedNames.filterNot {
            SmartQueryEngine.normalizeModelKeyForMatch(it) in excludedKeys
        }
        val excludedCount = (allMergedNames.size - filteredNames.size).coerceAtLeast(0)

        val specSummary = heroSpec?.let { spec ->
            val edge = if (spec.isCurved) "Curved" else "Flat"
            val sizePart = if (spec.displayInches > 4.0) {
                String.format(Locale.US, "%.2f\"", spec.displayInches).replace(".00\"", "\"")
            } else ""
            listOf(sizePart, edge, spec.formattedCutoutLabel()).filter { it.isNotBlank() }.joinToString(" • ")
        }

        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        // HONEST "EXACT MODEL ONLY • NO SHARED TWIN" STATE — ZERO FUZZY GUESSING!
        if (filteredNames.isEmpty()) {
            val respondingName = onlineAiResult?.respondingAiName ?: AI_NAME_EXACT_FIT
            val respondingId = onlineAiResult?.modelId ?: "exact-fit-lock"
            val exactHint = buildExactFitOnlyHint(effectiveHeroModel, heroSpec)
            val exactSources = ArrayList<String>(3).apply {
                if (heroSpec != null) add("GSMArena Spec")
                if (onlineAiResult != null) add("Online AI")
                add("Exact Fit")
            }
            val resp = AiCompatibilityResponse(
                query = rawInput,
                normalizedQuery = effectiveHeroModel,
                respondingAiName = respondingName,
                respondingModelId = respondingId,
                matchedModels = emptyList(),
                rawText = "",
                latencyMs = latency,
                stageTag = STAGE_EXACT_FIT_ONLY,
                specSummary = specSummary,
                wasTypoCorrected = normalized.wasTypoCorrected,
                isFuzzyFallback = false,
                fromCache = false,
                heroSpec = heroSpec,
                masterModelName = effectiveHeroModel,
                masterImageUrl = heroSpec?.imageUrl.orEmpty(),
                matchedItems = emptyList(),
                excludedCount = excludedCount,
                activeSources = exactSources,
                isExactFitOnly = true,
                exactFitHint = exactHint
            )
            responseCache.put(key, resp)
            return@withContext resp
        }

        val activeSources = ArrayList<String>(5).apply {
            if (validatedCatalogModels.isNotEmpty()) add("Mold")
            if (heroSpec != null || gsmCompatibleSpecs.isNotEmpty()) add("Spec")
            if (validatedTwins.isNotEmpty()) add("Twin")
            if (validatedOnlineAiModels.isNotEmpty()) add("Online AI")
            if (validatedRetailModels.isNotEmpty()) add("Web")
        }

        val specByKey = HashMap<String, DeviceSpecEntity>().apply {
            heroSpec?.let { put(it.modelKey, it) }
            gsmCompatibleSpecs.forEach { put(it.modelKey, it) }
        }
        val twinKeySet = validatedTwins.map { SmartQueryEngine.normalizeModelKeyForMatch(it) }.toSet()
        val gsmKeySet = gsmCompatibleSpecs.map { it.modelKey }.toSet()
        val onlineAiKeySet = validatedOnlineAiModels.map { SmartQueryEngine.normalizeModelKeyForMatch(it) }.toSet()

        val effectiveHeroKey = SmartQueryEngine.normalizeModelKeyForMatch(effectiveHeroModel)
        val masterCandidate = selectMasterModel(
            searchedModel = effectiveHeroModel,
            heroSpec = heroSpec,
            siblings = filteredNames,
            specByKey = specByKey
        )
        val masterKey = SmartQueryEngine.normalizeModelKeyForMatch(masterCandidate)

        val matchedItems = buildMatchedPhoneItems(
            searchedModel = effectiveHeroModel,
            searchedKey = effectiveHeroKey,
            heroSpec = heroSpec,
            masterKey = masterKey,
            siblingModels = filteredNames,
            specByKey = specByKey,
            twinKeySet = twinKeySet,
            gsmKeySet = gsmKeySet,
            onlineAiKeySet = onlineAiKeySet
        )

        val masterImage = matchedItems.firstOrNull { it.modelKey == masterKey }?.imageUrl
            ?: heroSpec?.imageUrl.orEmpty()

        val engineSubtitle = when {
            validatedCatalogModels.isNotEmpty() && heroSpec != null -> "Mold + Spec Consensus"
            validatedCatalogModels.isNotEmpty() && validatedRetailModels.isNotEmpty() -> "Mold + Web Consensus"
            validatedCatalogModels.isNotEmpty() -> "Factory Mold Consensus"
            validatedOnlineAiModels.isNotEmpty() && onlineAiResult != null -> onlineAiResult.respondingAiName
            heroSpec != null && gsmModelNames.isNotEmpty() -> "GSMArena Spec + Rebrand Match"
            validatedTwins.isNotEmpty() -> "Verified Twin Match"
            else -> "Spec + Web Consensus"
        }
        val stageTag = activeSources.joinToString(" + ").ifBlank { "VERIFIED" }

        val resp = AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = effectiveHeroModel,
            respondingAiName = engineSubtitle,
            respondingModelId = onlineAiResult?.modelId ?: "consensus-engine-v6",
            matchedModels = filteredNames,
            rawText = formatBulletList(filteredNames),
            latencyMs = latency,
            stageTag = stageTag,
            specSummary = specSummary,
            wasTypoCorrected = normalized.wasTypoCorrected,
            isFuzzyFallback = false,
            fromCache = false,
            heroSpec = heroSpec,
            masterModelName = masterCandidate,
            masterImageUrl = masterImage,
            matchedItems = matchedItems,
            excludedCount = excludedCount,
            activeSources = activeSources,
            isExactFitOnly = false,
            exactFitHint = null
        )
        responseCache.put(key, resp)
        resp
    }

    // =========================================================================
    // TASK 2: FREE KEYLESS ONLINE AI CASCADE + OPTIONAL CUSTOM API KEY OVERRIDE
    // =========================================================================

    private suspend fun queryOnlineAiCascade(
        searchedModel: String,
        bypassCache: Boolean,
        onStageChanged: (stageAiName: String, stageSubtitle: String) -> Unit
    ): OnlineAiQueryResult? {
        val cacheKey = SmartQueryEngine.normalizeModelKeyForMatch(searchedModel)
        if (cacheKey.length < 2) return null

        if (!bypassCache) {
            onlineAiCache.get(cacheKey)?.let { return it }
        }

        // 0. Optional user-provided API key override from Settings (only if user configured one)
        val (customProvider, customKey) = try {
            themePreferences.getCustomAiOverride()
        } catch (_: Throwable) {
            "none" to ""
        }
        if (customKey.isNotBlank() && customProvider != "none") {
            val customResult = queryCustomUserApiProvider(
                provider = customProvider,
                apiKey = customKey,
                searchedModel = searchedModel,
                onStageChanged = onStageChanged
            )
            if (customResult != null) {
                onlineAiCache.put(cacheKey, customResult)
                return customResult
            }
        }

        currentCoroutineContext().ensureActive()

        // 1. Primary Keyless Endpoint: Pollinations AI (POST openai -> POST deepseek -> GET fallback)
        onStageChanged(
            AI_NAME_POLLINATIONS,
            "Asking Pollinations AI (GPT / DeepSeek) for exact twins of \"$searchedModel\"..."
        )
        val pollinationsResult = queryPollinationsKeyless(searchedModel)
        if (pollinationsResult != null) {
            onlineAiCache.put(cacheKey, pollinationsResult)
            return pollinationsResult
        }

        currentCoroutineContext().ensureActive()

        // 2. Secondary Keyless Fallback: Kilo Free Open Router (model: kilo-auto/free)
        onStageChanged(
            AI_NAME_KILO_ROUTER,
            "Switching to Kilo Free Router for exact twins of \"$searchedModel\"..."
        )
        val kiloResult = queryKiloFreeRouter(searchedModel)
        if (kiloResult != null) {
            onlineAiCache.put(cacheKey, kiloResult)
            return kiloResult
        }

        return null
    }

    private suspend fun queryPollinationsKeyless(searchedModel: String): OnlineAiQueryResult? {
        val userPrompt = "Find exact tempered glass matching phone models for: $searchedModel"

        // Attempt 1a: POST https://text.pollinations.ai/ with model = "openai"
        val openaiText = postChatCompletion(
            url = POLLINATIONS_POST_URL,
            model = "openai",
            systemPrompt = ONLINE_AI_SYSTEM_PROMPT,
            userPrompt = userPrompt,
            bearerToken = null
        )
        if (!openaiText.isNullOrBlank()) {
            return parseOnlineAiReply(
                rawReply = openaiText,
                searchedModel = searchedModel,
                aiName = AI_NAME_POLLINATIONS,
                modelId = "pollinations-openai"
            )
        }

        currentCoroutineContext().ensureActive()

        // Attempt 1b: Automatic retry with model = "deepseek"
        val deepseekText = postChatCompletion(
            url = POLLINATIONS_POST_URL,
            model = "deepseek",
            systemPrompt = ONLINE_AI_SYSTEM_PROMPT,
            userPrompt = userPrompt,
            bearerToken = null
        )
        if (!deepseekText.isNullOrBlank()) {
            return parseOnlineAiReply(
                rawReply = deepseekText,
                searchedModel = searchedModel,
                aiName = AI_NAME_POLLINATIONS,
                modelId = "pollinations-deepseek"
            )
        }

        currentCoroutineContext().ensureActive()

        // Attempt 1c: Automatic GET https://text.pollinations.ai/{encodedPrompt} fallback
        val getText = getPollinationsPrompt(
            combinedPrompt = "$ONLINE_AI_SYSTEM_PROMPT\n\n$userPrompt"
        )
        if (!getText.isNullOrBlank()) {
            return parseOnlineAiReply(
                rawReply = getText,
                searchedModel = searchedModel,
                aiName = AI_NAME_POLLINATIONS,
                modelId = "pollinations-get"
            )
        }
        return null
    }

    private suspend fun queryKiloFreeRouter(searchedModel: String): OnlineAiQueryResult? {
        val userPrompt = "Find exact tempered glass matching phone models for: $searchedModel"
        val reply = postChatCompletion(
            url = KILO_CHAT_COMPLETIONS_URL,
            model = "kilo-auto/free",
            systemPrompt = ONLINE_AI_SYSTEM_PROMPT,
            userPrompt = userPrompt,
            bearerToken = null
        ) ?: return null

        return parseOnlineAiReply(
            rawReply = reply,
            searchedModel = searchedModel,
            aiName = AI_NAME_KILO_ROUTER,
            modelId = "kilo-auto/free"
        )
    }

    private suspend fun queryCustomUserApiProvider(
        provider: String,
        apiKey: String,
        searchedModel: String,
        onStageChanged: (String, String) -> Unit
    ): OnlineAiQueryResult? {
        val userPrompt = "Find exact tempered glass matching phone models for: $searchedModel"
        return when (provider) {
            "gemini" -> {
                onStageChanged("Online AI • Gemini (Custom Key)", "Querying Google Gemini AI Studio for \"$searchedModel\"...")
                val reply = postGeminiGenerateContent(apiKey, ONLINE_AI_SYSTEM_PROMPT, userPrompt)
                if (!reply.isNullOrBlank()) {
                    parseOnlineAiReply(reply, searchedModel, "Online AI • Gemini (Custom Key)", "gemini-2.0-flash")
                } else null
            }
            "groq" -> {
                onStageChanged("Online AI • Groq (Custom Key)", "Querying Groq Llama for \"$searchedModel\"...")
                val reply = postChatCompletion(
                    url = GROQ_CHAT_COMPLETIONS_URL,
                    model = "llama-3.3-70b-versatile",
                    systemPrompt = ONLINE_AI_SYSTEM_PROMPT,
                    userPrompt = userPrompt,
                    bearerToken = apiKey
                )
                if (!reply.isNullOrBlank()) {
                    parseOnlineAiReply(reply, searchedModel, "Online AI • Groq (Custom Key)", "groq-llama-3.3-70b")
                } else null
            }
            "openrouter" -> {
                onStageChanged("Online AI • OpenRouter (Custom Key)", "Querying OpenRouter for \"$searchedModel\"...")
                val reply = postChatCompletion(
                    url = OPENROUTER_CHAT_COMPLETIONS_URL,
                    model = "openrouter/auto",
                    systemPrompt = ONLINE_AI_SYSTEM_PROMPT,
                    userPrompt = userPrompt,
                    bearerToken = apiKey
                )
                if (!reply.isNullOrBlank()) {
                    parseOnlineAiReply(reply, searchedModel, "Online AI • OpenRouter (Custom Key)", "openrouter-auto")
                } else null
            }
            else -> null
        }
    }

    private suspend fun postChatCompletion(
        url: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        bearerToken: String?
    ): String? = withTimeoutOrNull(ONLINE_AI_TIMEOUT_MS + 400L) {
        try {
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.0)
                put(
                    "messages",
                    JSONArray().apply {
                        put(JSONObject().put("role", "system").put("content", systemPrompt))
                        put(JSONObject().put("role", "user").put("content", userPrompt))
                    }
                )
            }
            val reqBuilder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json, text/plain;q=0.9")
                .header("User-Agent", RETAIL_BROWSER_USER_AGENT)
            if (!bearerToken.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer $bearerToken")
            }

            onlineAiClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withTimeoutOrNull null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isBlank()) return@withTimeoutOrNull null
                extractTextFromAiBody(body)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(AI_REPO_TAG, "Online AI POST skipped ($url / $model): ${t.message}")
            null
        }
    }

    private suspend fun getPollinationsPrompt(combinedPrompt: String): String? =
        withTimeoutOrNull(ONLINE_AI_TIMEOUT_MS + 400L) {
            try {
                val encoded = URLEncoder.encode(combinedPrompt, "UTF-8").replace("+", "%20")
                val url = "$POLLINATIONS_GET_BASE_URL$encoded?model=openai"
                val req = Request.Builder()
                    .url(url)
                    .get()
                    .header("Accept", "text/plain, application/json;q=0.8")
                    .header("User-Agent", RETAIL_BROWSER_USER_AGENT)
                    .build()
                onlineAiClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withTimeoutOrNull null
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (body.isBlank()) return@withTimeoutOrNull null
                    extractTextFromAiBody(body)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.d(AI_REPO_TAG, "Pollinations GET fallback skipped: ${t.message}")
                null
            }
        }

    private suspend fun postGeminiGenerateContent(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String
    ): String? = withTimeoutOrNull(ONLINE_AI_TIMEOUT_MS + 400L) {
        try {
            val payload = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemPrompt))
                    )
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", userPrompt))
                        )
                    )
                )
                put("generationConfig", JSONObject().put("temperature", 0.0))
            }
            val req = Request.Builder()
                .url("$GEMINI_API_BASE_URL${URLEncoder.encode(apiKey, "UTF-8")}")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json")
                .build()
            onlineAiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withTimeoutOrNull null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isBlank()) return@withTimeoutOrNull null
                val json = JSONObject(body)
                val candidates = json.optJSONArray("candidates") ?: return@withTimeoutOrNull null
                val parts = candidates.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?: return@withTimeoutOrNull null
                parts.optJSONObject(0)?.optString("text", "")?.trim()?.takeIf { it.isNotBlank() }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(AI_REPO_TAG, "Custom Gemini request skipped: ${t.message}")
            null
        }
    }

    private fun extractTextFromAiBody(body: String): String? {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return null
        // Reject HTML error pages (Cloudflare/rate-limit pages)
        if (trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true)
        ) {
            return null
        }
        if (trimmed.startsWith("{")) {
            try {
                val json = JSONObject(trimmed)
                val choices = json.optJSONArray("choices")
                if (choices != null && choices.length() > 0) {
                    val content = choices.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content", "")
                        ?.trim()
                        .orEmpty()
                    if (content.isNotBlank()) return content
                    val text = choices.optJSONObject(0)?.optString("text", "")?.trim().orEmpty()
                    if (text.isNotBlank()) return text
                }
                val directContent = json.optString("content", "").trim()
                if (directContent.isNotBlank()) return directContent
                val directText = json.optString("text", "").trim()
                if (directText.isNotBlank()) return directText
                if (json.has("error")) return null
            } catch (_: Throwable) {
                // Fall through to plain text parsing
            }
        }
        return trimmed
    }

    private fun parseOnlineAiReply(
        rawReply: String,
        searchedModel: String,
        aiName: String,
        modelId: String
    ): OnlineAiQueryResult {
        // Strip <think>...</think> blocks emitted by reasoning models like DeepSeek
        val withoutThink = rawReply.replace(Regex("""(?is)<think>.*?</think>"""), " ").trim()
        if (withoutThink.isBlank() || NONE_REPLY_REGEX.containsMatchIn(withoutThink)) {
            return OnlineAiQueryResult(
                models = emptyList(),
                respondingAiName = aiName,
                modelId = modelId,
                confirmedNone = true
            )
        }

        val parsed = ArrayList<String>(10)
        val seen = HashSet<String>()
        val lines = withoutThink.lines()
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (NONE_REPLY_REGEX.containsMatchIn(trimmed)) {
                return OnlineAiQueryResult(
                    models = emptyList(),
                    respondingAiName = aiName,
                    modelId = modelId,
                    confirmedNone = true
                )
            }
            // Strip bullet prefix & markdown formatting & trailing explanatory notes after " - " or " ("
            var candidate = BULLET_PREFIX_REGEX.replace(trimmed, "")
            candidate = MARKDOWN_WRAPPER_REGEX.replace(candidate, "")
            candidate = candidate.substringBefore(" — ").substringBefore(" – ").substringBefore(" - ")
            candidate = candidate.substringBefore(":").trim()
            if (candidate.length !in 4..44) continue
            if (candidate.split(MULTI_SPACE_REGEX).size > 6) continue

            val cleaned = cleanCatalogModelName(candidate) ?: continue
            if (!cleaned.any(Char::isDigit)) continue
            if (SmartQueryEngine.areExactSameModel(searchedModel, cleaned)) continue
            if (SmartQueryEngine.hasSeriesVariantConflict(searchedModel, cleaned)) continue

            val candKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
            if (candKey.length >= 3 && seen.add(candKey)) {
                parsed.add(cleaned)
                if (parsed.size >= 8) break
            }
        }

        return OnlineAiQueryResult(
            models = parsed,
            respondingAiName = aiName,
            modelId = modelId,
            confirmedNone = parsed.isEmpty()
        )
    }

    /**
     * Mandatory GSMArena Physical Guardrail applied concurrently to every Online AI candidate:
     * - Rejects suffix conflicts (`M01` vs `M01s`, `T5` vs `T5x`, `A10` vs `A10s`).
     * - Verifies GSMArena specs (Room cache or live fetch): rejects any candidate whose
     *   display diagonal differs by > 0.04", body height/width differs by > 0.25mm, or Flat/Curved differs.
     */
    private suspend fun filterOnlineAiWithPhysicalGuardrail(
        candidates: List<String>,
        searchedModel: String,
        heroSpec: DeviceSpecEntity?
    ): List<String> = coroutineScope {
        candidates.take(6).map { candidate ->
            async(Dispatchers.IO) {
                val ok = gsmArenaRepository.verifyOnlineAiCandidateCompatibility(
                    hero = heroSpec,
                    searchedModel = searchedModel,
                    candidateModel = candidate
                )
                if (ok) candidate else null
            }
        }.awaitAll().filterNotNull()
    }

    private fun selectMasterModel(
        searchedModel: String,
        heroSpec: DeviceSpecEntity?,
        siblings: List<String>,
        specByKey: Map<String, DeviceSpecEntity>
    ): String {
        if (siblings.isEmpty()) return searchedModel
        val knownAsFirst = heroSpec?.knownAsList()?.firstOrNull { alias ->
            siblings.any { SmartQueryEngine.areExactSameModel(alias, it) }
        }
        if (!knownAsFirst.isNullOrBlank()) return knownAsFirst
        val withPhoto = siblings.firstOrNull { sib ->
            val k = SmartQueryEngine.normalizeModelKeyForMatch(sib)
            specByKey[k]?.imageUrl?.isNotBlank() == true
        }
        return withPhoto ?: siblings.firstOrNull() ?: searchedModel
    }

    private suspend fun buildMatchedPhoneItems(
        searchedModel: String,
        searchedKey: String,
        heroSpec: DeviceSpecEntity?,
        masterKey: String,
        siblingModels: List<String>,
        specByKey: Map<String, DeviceSpecEntity>,
        twinKeySet: Set<String>,
        gsmKeySet: Set<String>,
        onlineAiKeySet: Set<String>
    ): List<MatchedPhoneItem> {
        val items = ArrayList<MatchedPhoneItem>(siblingModels.size + 1)
        val seenKeys = HashSet<String>()

        if (searchedKey.isNotEmpty() && seenKeys.add(searchedKey)) {
            items.add(
                MatchedPhoneItem(
                    modelKey = searchedKey,
                    model = searchedModel,
                    brand = heroSpec?.brand?.ifBlank { GsmArenaRepository.extractBrandFromModel(searchedModel) }
                        ?: GsmArenaRepository.extractBrandFromModel(searchedModel),
                    imageUrl = heroSpec?.imageUrl.orEmpty(),
                    displayInches = heroSpec?.displayInches ?: 0.0,
                    sourceTag = "Searched",
                    isSearched = true,
                    isMaster = searchedKey == masterKey
                )
            )
        }

        for (modelName in siblingModels) {
            val cleanName = modelName.trim()
            val key = SmartQueryEngine.normalizeModelKeyForMatch(cleanName)
            if (key.length < 2 || !seenKeys.add(key)) continue
            val spec = specByKey[key] ?: gsmArenaRepository.findBestLocalSpec(cleanName, key)
            val sourceTag = when {
                key in twinKeySet && key in gsmKeySet -> "Verified + GSMArena"
                key in gsmKeySet -> "GSMArena Match"
                key in twinKeySet -> "Verified Twin"
                key in onlineAiKeySet -> "Online AI Verified"
                else -> "Catalog Mold"
            }
            items.add(
                MatchedPhoneItem(
                    modelKey = key,
                    model = spec?.model?.ifBlank { cleanName } ?: cleanName,
                    brand = spec?.brand?.ifBlank { GsmArenaRepository.extractBrandFromModel(cleanName) }
                        ?: GsmArenaRepository.extractBrandFromModel(cleanName),
                    imageUrl = spec?.imageUrl.orEmpty(),
                    displayInches = spec?.displayInches ?: (heroSpec?.displayInches ?: 0.0),
                    sourceTag = sourceTag,
                    isSearched = false,
                    isMaster = key == masterKey
                )
            )
        }
        return items
    }

    private fun lookupVerifiedTwins(rawInput: String, normalized: NormalizedQueryResult): List<String> {
        val rawHits = SmartQueryEngine.getAliasGroupModels(normalized.coreQuery, limit = 16)
            .ifEmpty { SmartQueryEngine.getAliasGroupModels(normalized.correctedQuery, limit = 16) }
            .ifEmpty { SmartQueryEngine.getAliasGroupModels(rawInput, limit = 16) }
        return rawHits.mapNotNull { cleanCatalogModelName(it) }
            .filterNot { SmartQueryEngine.areExactSameModel(normalized.coreQuery, it) }
            .distinctBy { SmartQueryEngine.normalizeModelKeyForMatch(it) }
    }

    /**
     * Builds up to 2 fast, non-destructive search queries for direct mold lookup.
     * NEVER drops tier/suffix words (Lite/Pro/Ultra/s/x) and NEVER searches broad single-brand tokens.
     */
    private fun buildFastDirectQueries(searchedModel: String): List<String> {
        val queries = LinkedHashSet<String>()
        val core = SmartQueryEngine.normalizeCatalogModelLabel(searchedModel).ifBlank { searchedModel.trim() }
        if (core.length >= 2) queries.add(core)

        val lowerCore = core.lowercase(Locale.ROOT)
        if (lowerCore.startsWith("samsung galaxy ")) {
            val shortSamsung = "Samsung " + core.substring("samsung galaxy ".length).trim()
            if (shortSamsung.length >= 5) queries.add(shortSamsung)
        }

        if (queries.size < 2) {
            SmartQueryEngine.generateSpacingVariants(core).firstOrNull()?.let { variant ->
                if (variant.length >= 3) queries.add(variant)
            }
        }

        if (queries.size < 2) {
            val noBrand = SmartQueryEngine.dropLeadingBrand(core)
            if (!noBrand.equals(core, ignoreCase = true) && noBrand.length >= 4 && noBrand.any { it.isDigit() }) {
                queries.add(noBrand)
            }
        }
        return queries.take(2)
    }

    /**
     * Stage 2: Runs fast direct Meibo and NE-Minute lookups concurrently (3.5s cap each)
     * and applies STRICT whole-model mold-match filtering:
     * - A product card / NE-Minute device group ONLY contributes sibling models if that card/group
     *   explicitly lists the EXACT searched model (or its verified twin alias).
     * - Zero substring/prefix leakage (`M01` never matches a card that only lists `M01s`).
     */
    private suspend fun synthesizeFromDualCatalogsStrict(
        searchedModel: String,
        verifiedTwins: List<String>,
        bypassCache: Boolean
    ): List<String> = coroutineScope {
        val fastQueries = buildFastDirectQueries(searchedModel)
        if (fastQueries.isEmpty()) return@coroutineScope emptyList()

        val targetKeys = buildStrictTargetKeys(searchedModel, verifiedTwins)
        val searchedBrand = extractLeadingBrandToken(searchedModel)
        val searchedNoBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(
            SmartQueryEngine.dropLeadingBrand(searchedModel)
        )

        val meiboDeferred = async {
            withTimeoutOrNull(CATALOG_SOURCE_TIMEOUT_MS) {
                fetchDirectMeiboMolds(
                    queries = fastQueries,
                    targetKeys = targetKeys,
                    searchedBrand = searchedBrand,
                    searchedNoBrandKey = searchedNoBrandKey,
                    bypassCache = bypassCache
                )
            }.orEmpty()
        }

        val neMinuteDeferred = async {
            withTimeoutOrNull(CATALOG_SOURCE_TIMEOUT_MS) {
                fetchDirectNeMinuteMolds(
                    queries = fastQueries,
                    targetKeys = targetKeys,
                    searchedBrand = searchedBrand,
                    searchedNoBrandKey = searchedNoBrandKey,
                    bypassCache = bypassCache
                )
            }.orEmpty()
        }

        val meiboMoldGroups = meiboDeferred.await()
        val neMinuteMoldGroups = neMinuteDeferred.await()

        data class MoldConsensusEntry(val label: String, val score: Int, val sourcesMask: Int, val moldCount: Int)
        val scoreMap = LinkedHashMap<String, MoldConsensusEntry>()

        fun recordFromVerifiedMold(moldModels: List<String>, baseWeight: Int, sourceBit: Int) {
            for (cleaned in moldModels) {
                val candKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
                if (candKey.length < 3 || SmartQueryEngine.areExactSameModel(searchedModel, cleaned)) continue

                val isVerifiedTwin = SmartQueryEngine.areVerifiedTwins(searchedModel, cleaned) ||
                    verifiedTwins.any { SmartQueryEngine.areExactSameModel(it, cleaned) }
                val hasTierConflict = SmartQueryEngine.hasTierOrScreenConflict(searchedModel, cleaned)
                val hasSeriesVariantConflict = SmartQueryEngine.hasSeriesVariantConflict(searchedModel, cleaned)

                // A tight verified factory mold (<= 10 models) explicitly listing the exact searched model
                // together with another model is trusted; broad noisy catalog dumps (> 10 models) never bypass
                // strict suffix/variant isolation.
                if (hasSeriesVariantConflict && !isVerifiedTwin && moldModels.size > 10) {
                    continue
                }
                if (hasTierConflict && !hasSeriesVariantConflict && !isVerifiedTwin && moldModels.size > 10) {
                    continue
                }

                val existing = scoreMap[candKey]
                if (existing == null) {
                    scoreMap[candKey] = MoldConsensusEntry(
                        label = cleaned,
                        score = baseWeight,
                        sourcesMask = sourceBit,
                        moldCount = 1
                    )
                } else {
                    val bestLabel = chooseCleanerLabel(existing.label, cleaned)
                    val combinedMask = existing.sourcesMask or sourceBit
                    scoreMap[candKey] = MoldConsensusEntry(
                        label = bestLabel,
                        score = existing.score + baseWeight,
                        sourcesMask = combinedMask,
                        moldCount = existing.moldCount + 1
                    )
                }
            }
        }

        meiboMoldGroups.forEachIndexed { idx, group ->
            val weight = (12 - idx).coerceAtLeast(4)
            recordFromVerifiedMold(group, weight, sourceBit = 1)
        }
        neMinuteMoldGroups.forEachIndexed { idx, group ->
            val weight = (12 - idx).coerceAtLeast(4)
            recordFromVerifiedMold(group, weight, sourceBit = 2)
        }

        scoreMap.values
            .sortedByDescending { entry ->
                val dualSourceBonus = if (entry.sourcesMask == 3) 400 else 0
                val multiMoldBonus = (entry.moldCount - 1).coerceAtLeast(0) * 35
                dualSourceBonus + multiMoldBonus + entry.score * 10 +
                    (SmartQueryEngine.fuzzyScore(searchedModel, entry.label) * 15.0).toInt()
            }
            .map { it.label }
            .take(18)
    }

    private suspend fun fetchDirectMeiboMolds(
        queries: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        searchedNoBrandKey: String,
        bypassCache: Boolean
    ): List<List<String>> {
        val verifiedMolds = ArrayList<List<String>>()
        for (q in queries) {
            currentCoroutineContext().ensureActive()
            val products = try {
                weilitelRepository.fetchProducts(
                    categoryId = "",
                    keyword = q,
                    pageIndex = 1,
                    context = appContext,
                    bypassCache = bypassCache
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(AI_REPO_TAG, "Fast Meibo lookup skipped for '$q': ${t.message}")
                emptyList()
            }

            for (product in products.take(16)) {
                val rawEntries = if (product.mobiles.isNotEmpty()) {
                    product.mobiles.flatMap { splitCatalogEntry(it) }
                } else {
                    splitCatalogEntry(product.title)
                }
                val cleanedEntries = cleanAndDeduplicateMoldEntries(rawEntries, product.title, searchedBrand)
                if (moldContainsTarget(cleanedEntries, product.title, targetKeys, searchedBrand, searchedNoBrandKey)) {
                    verifiedMolds.add(cleanedEntries)
                    if (verifiedMolds.size >= 6) break
                }
            }
            if (verifiedMolds.isNotEmpty()) break
        }
        return verifiedMolds
    }

    private suspend fun fetchDirectNeMinuteMolds(
        queries: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        searchedNoBrandKey: String,
        bypassCache: Boolean
    ): List<List<String>> {
        val verifiedMolds = ArrayList<List<String>>()
        for (q in queries) {
            currentCoroutineContext().ensureActive()
            val items = try {
                neMinuteScraper.scrapeProductModels(keyword = q, bypassCache = bypassCache)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(AI_REPO_TAG, "Fast NE-Minute lookup skipped for '$q': ${t.message}")
                emptyList()
            }

            for (item in items.take(16)) {
                val candidateGroups = if (item.deviceGroups.isNotEmpty()) {
                    item.deviceGroups.map { it.devices }
                } else {
                    listOf(item.compatibleDevices)
                }
                for (rawGroup in candidateGroups) {
                    val splitParts = rawGroup.flatMap { splitCatalogEntry(it) }
                    val cleanedEntries = cleanAndDeduplicateMoldEntries(splitParts, item.title, searchedBrand)
                    if (moldContainsTarget(cleanedEntries, item.title, targetKeys, searchedBrand, searchedNoBrandKey)) {
                        verifiedMolds.add(cleanedEntries)
                        if (verifiedMolds.size >= 6) break
                    }
                }
                if (verifiedMolds.size >= 6) break
            }
            if (verifiedMolds.isNotEmpty()) break
        }
        return verifiedMolds
    }

    private fun buildStrictTargetKeys(searchedModel: String, verifiedTwins: List<String>): Set<String> {
        val keys = HashSet<String>()
        keys.addAll(SmartQueryEngine.equivalentModelKeys(searchedModel))
        verifiedTwins.forEach { twin ->
            keys.addAll(SmartQueryEngine.equivalentModelKeys(twin))
        }
        return keys
    }

    /**
     * Strict Whole-Model Mold Membership Check:
     * Returns true ONLY if at least one normalized model inside this exact glass mold equals
     * the exact searched model (or one of its verified twins) via strict token equality (`in targetKeys`),
     * OR matches the exact brandless model token (`entryKey == searchedNoBrandKey`) when the card belongs
     * to the exact same brand. Never uses substring/prefix matching (`m01` NEVER matches `m01s`).
     */
    private fun moldContainsTarget(
        cleanedMoldEntries: List<String>,
        cardTitle: String,
        targetKeys: Set<String>,
        searchedBrand: String?,
        searchedNoBrandKey: String
    ): Boolean {
        if (cleanedMoldEntries.isEmpty() || targetKeys.isEmpty()) return false

        val normalizedTitle = SmartQueryEngine.normalizeCatalogModelLabel(cardTitle).lowercase(Locale.ROOT)
        val cardMentionsBrand = searchedBrand != null && (
            normalizedTitle.contains(searchedBrand) ||
                cleanedMoldEntries.any { extractLeadingBrandToken(it) == searchedBrand }
            )

        for (entry in cleanedMoldEntries) {
            val entryKeys = SmartQueryEngine.equivalentModelKeys(entry)
            if (entryKeys.isEmpty()) continue
            if (entryKeys.any { it in targetKeys }) return true

            val entryKey = SmartQueryEngine.normalizeModelKeyForMatch(entry)
            if (cardMentionsBrand &&
                searchedNoBrandKey.length >= 3 &&
                entryKey == searchedNoBrandKey &&
                extractLeadingBrandToken(entry) == null
            ) {
                return true
            }
        }
        return false
    }

    private fun cleanAndDeduplicateMoldEntries(
        rawEntries: List<String>,
        cardTitle: String,
        fallbackBrand: String?
    ): List<String> {
        val out = ArrayList<String>(rawEntries.size)
        val seenKeys = HashSet<String>()
        val titleBrand = extractLeadingBrandToken(SmartQueryEngine.normalizeCatalogModelLabel(cardTitle))
            ?: fallbackBrand

        for (raw in rawEntries) {
            val cleaned = cleanCatalogModelName(raw) ?: continue
            val existingBrand = extractLeadingBrandToken(cleaned)
            val mentionsOtherBrandOrLine = containsAnyBrandOrDistinctLine(cleaned)

            val labeled = if (existingBrand == null &&
                !mentionsOtherBrandOrLine &&
                titleBrand != null &&
                cleaned.any { it.isDigit() } &&
                cleaned.length <= 10
            ) {
                SmartQueryEngine.normalizeCanonicalChipLabel("$titleBrand $cleaned").ifBlank { cleaned }
            } else {
                cleaned
            }

            val key = SmartQueryEngine.normalizeModelKeyForMatch(labeled)
            if (key.length >= 2 && seenKeys.add(key)) {
                out.add(labeled)
            }
        }
        return out
    }

    private fun containsAnyBrandOrDistinctLine(label: String): Boolean {
        val lower = label.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false
        val tokens = lower.split(Regex("""[\s\-/+]+""")).filter { it.isNotEmpty() }
        val knownNonBrandlessTokens = setOf(
            "iqoo", "nothing", "cmf", "phone", "moto", "motorola", "mt", "redmi", "poco",
            "xiaomi", "realme", "narzo", "oppo", "reno", "find", "oneplus", "nord",
            "samsung", "galaxy", "honor", "huawei", "mate", "nova", "iphone", "ipad",
            "apple", "google", "pixel", "tecno", "spark", "camon", "pova", "infinix",
            "itel", "nokia", "hmd", "lava", "sony", "xperia", "asus", "rog", "lenovo",
            "nubia", "zte", "meizu", "vivo"
        )
        return tokens.any { it in knownNonBrandlessTokens }
    }

    private fun extractLeadingBrandToken(label: String): String? {
        val lower = label.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return null
        val firstWord = lower.substringBefore(' ')
        return when (firstWord) {
            "honor", "huawei", "xiaomi", "redmi", "poco", "samsung", "galaxy",
            "vivo", "iqoo", "oppo", "realme", "oneplus", "motorola", "moto", "mt",
            "tecno", "infinix", "itel", "iphone", "ipad", "apple", "google", "pixel",
            "nothing", "cmf", "nokia", "meizu", "nubia", "zte", "lenovo", "lava", "asus", "sony", "hmd" ->
                when (firstWord) {
                    "galaxy" -> "samsung"
                    "moto", "mt" -> "motorola"
                    "apple", "ipad" -> "iphone"
                    "pixel" -> "google"
                    else -> firstWord
                }
            else -> null
        }
    }

    private fun chooseCleanerLabel(existing: String, candidate: String): String {
        val existingHasParen = existing.contains('(')
        val candHasParen = candidate.contains('(')
        if (existingHasParen && !candHasParen) return candidate
        if (!existingHasParen && candHasParen) return existing
        val existingHasRedundantVivoIqoo = existing.startsWith("Vivo iQOO", ignoreCase = true)
        val candHasRedundantVivoIqoo = candidate.startsWith("Vivo iQOO", ignoreCase = true)
        if (existingHasRedundantVivoIqoo && !candHasRedundantVivoIqoo) return candidate
        if (!existingHasRedundantVivoIqoo && candHasRedundantVivoIqoo) return existing
        return if (candidate.length in 4 until existing.length) candidate else existing
    }

    private fun splitCatalogEntry(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(SLASH_SPLIT_REGEX).map { it.trim() }.filter { it.length >= 2 }
    }

    private fun cleanCatalogModelName(raw: String): String? {
        val translated = SmartQueryEngine.normalizeCatalogModelLabel(raw)
        if (translated.isBlank()) return null
        val noGlassNoise = GLASS_NOISE_REGEX.replace(translated, " ")
        val canonical = SmartQueryEngine.normalizeCanonicalChipLabel(noGlassNoise)
        if (canonical.length < 3 || canonical.length > 42) return null
        if (!canonical.any { it.isLetter() }) return null
        val lower = canonical.lowercase(Locale.ROOT)
        if (lower.startsWith("model code") ||
            lower.startsWith("special glue") ||
            lower == "general" ||
            lower == "glass" ||
            lower == "none"
        ) {
            return null
        }
        return canonical
    }

    private suspend fun filterModelsByPhysicalLock(
        models: List<String>,
        heroSpec: DeviceSpecEntity?,
        allowSameDisplayFactoryMold: Boolean
    ): List<String> {
        if (models.isEmpty() || heroSpec == null) return models
        val kept = ArrayList<String>(models.size)
        for (model in models) {
            currentCoroutineContext().ensureActive()
            if (gsmArenaRepository.isModelPhysicallyCompatibleWithHero(
                    hero = heroSpec,
                    candidateModel = model,
                    allowSameDisplayFactoryMold = allowSameDisplayFactoryMold
                )
            ) {
                kept.add(model)
            }
        }
        return kept
    }

    private fun mergeConsensusModels(
        orderedLayers: List<List<String>>,
        searchedModel: String,
        limit: Int
    ): List<String> {
        val out = ArrayList<String>(limit)
        val seen = HashSet<String>()

        fun addIfNew(model: String) {
            if (out.size >= limit) return
            val cleaned = cleanCatalogModelName(model) ?: return
            if (SmartQueryEngine.areExactSameModel(searchedModel, cleaned)) return
            val key = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
            if (key.length >= 2 && seen.add(key)) {
                out.add(cleaned)
            }
        }

        for (layer in orderedLayers) {
            layer.forEach(::addIfNew)
            if (out.size >= limit) break
        }
        return out
    }

    /**
     * Free Keyless Web Retail Consensus (DuckDuckGo HTML snippet check):
     * Strictly requires word-boundary model match (`M01` != `M01s`, `T5` != `T5x`),
     * rejects suffix/tier conflicts, and requires multi-listing corroboration (`count >= 2`).
     */
    private suspend fun fetchWebRetailConsensus(
        searchedModel: String,
        bypassCache: Boolean
    ): List<String> {
        val cleanTarget = SmartQueryEngine.normalizeCatalogModelLabel(searchedModel).ifBlank { searchedModel.trim() }
        val cacheKey = SmartQueryEngine.normalizeModelKeyForMatch(cleanTarget)
        if (cacheKey.length < 3) return emptyList()

        if (!bypassCache) {
            retailConsensusCache.get(cacheKey)?.let { return it }
        }

        val hits = withTimeoutOrNull(RETAIL_WEB_TIMEOUT_MS) {
            try {
                val queryStr = "\"$cleanTarget\" tempered glass compatible"
                val encoded = URLEncoder.encode(queryStr, "UTF-8")
                val url = "https://html.duckduckgo.com/html/?q=$encoded"
                val client = NetworkHelper.createShortTimeoutClient(timeoutSeconds = 3L)
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", RETAIL_BROWSER_USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withTimeoutOrNull emptyList()
                    val html = resp.body?.string().orEmpty()
                    if (html.isBlank()) return@withTimeoutOrNull emptyList()
                    extractRetailConsensusModels(html, cleanTarget)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.d(AI_REPO_TAG, "Web retail consensus skipped for '$cleanTarget': ${t.message}")
                emptyList()
            }
        }.orEmpty()

        if (hits.isNotEmpty()) {
            retailConsensusCache.put(cacheKey, hits)
        }
        return hits
    }

    private fun extractRetailConsensusModels(
        html: String,
        searchedModel: String
    ): List<String> {
        val doc = Jsoup.parse(html)
        val resultBlocks = doc.select(".result, .web-result")
        if (resultBlocks.isEmpty()) return emptyList()

        val freqMap = LinkedHashMap<String, Pair<String, Int>>()

        for (block in resultBlocks.take(10)) {
            val titleText = block.selectFirst("a.result__a")?.text().orEmpty()
            val snippetText = block.selectFirst(".result__snippet")?.text().orEmpty()
            val combined = "$titleText • $snippetText"
            if (combined.length < 10) continue

            // Strict word-boundary match: "M01" must NOT match "M01s", "T5" must NOT match "T5x"/"T5 Pro"
            if (!SmartQueryEngine.containsExactModelWordBoundary(combined, searchedModel)) {
                continue
            }

            val lowerCombined = combined.lowercase(Locale.ROOT)
            if (!lowerCombined.contains("glass") &&
                !lowerCombined.contains("protector") &&
                !lowerCombined.contains("guard")
            ) {
                continue
            }

            val seenInBlock = HashSet<String>()
            for (match in RETAIL_PHONE_MENTION_REGEX.findAll(combined)) {
                val rawMention = match.groupValues.getOrNull(1)?.trim().orEmpty()
                val cleaned = cleanCatalogModelName(rawMention) ?: continue
                if (SmartQueryEngine.areExactSameModel(searchedModel, cleaned)) continue
                val candKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
                if (candKey.length < 4 || !seenInBlock.add(candKey)) continue
                if (!cleaned.any(Char::isDigit)) continue
                if (SmartQueryEngine.hasSeriesVariantConflict(searchedModel, cleaned)) {
                    continue
                }
                if (SmartQueryEngine.hasTierOrScreenConflict(searchedModel, cleaned) &&
                    !SmartQueryEngine.areVerifiedTwins(searchedModel, cleaned)
                ) {
                    continue
                }
                val existing = freqMap[candKey]
                if (existing == null) {
                    freqMap[candKey] = cleaned to 1
                } else {
                    freqMap[candKey] = chooseCleanerLabel(existing.first, cleaned) to (existing.second + 1)
                }
            }
        }

        // Only trust web snippet candidates corroborated across multiple retail listings (or verified twins)
        return freqMap.values
            .filter { (label, count) -> count >= 2 || SmartQueryEngine.areVerifiedTwins(searchedModel, label) }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(8)
    }
}
