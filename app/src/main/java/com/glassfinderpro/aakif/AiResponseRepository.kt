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
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val AI_REPO_TAG = "AiResponseRepository"
private const val CONSENSUS_TIMEOUT_MS = 2_500L
private const val CATALOG_SOURCE_TIMEOUT_MS = 2_200L
private const val CLOUD_AI_TIMEOUT_MS = 5_000L
private const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private const val GROQ_CHAT_COMPLETIONS_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val GEMINI_API_BASE_URL =
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key="

private const val CLOUD_AI_SYSTEM_PROMPT =
    "You are a mobile tempered glass compatibility expert. Only output confirmed identical screen-size and cutout twin phone models as a plain bullet list (- Brand Model). If no other phone shares the exact same front glass dimensions and camera notch/cutout, reply ONLY with: NONE. Never guess or mix different screen sizes or suffix variants (such as M01 5.7\" vs M01s 6.2\" or T5 vs T5x)."

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private val SLASH_SPLIT_REGEX = Regex("""\s*[/|,;、+]+\s*""")
private val GLASS_NOISE_REGEX = Regex(
    """(?i)\b(tempered|glass|screen|protector|guard|full\s*glue|uv|5d|6d|9d|11d|21d|hd\s*clear|matte|privacy|anti[- ]?glare|anti[- ]?spy|esd|super\s*d|og|borderless|clear|black\s*border|curved\s*glass|ceramic|0\.\d+\s*mm)\b"""
)
private val BULLET_PREFIX_REGEX = Regex("""^\s*(?:[-*•▪▸‣]+|\d+[.)])\s*""")
private val MARKDOWN_WRAPPER_REGEX = Regex("""[*_`]+""")
private val NONE_REPLY_REGEX = Regex("""(?i)^\s*(?:none|no\s+match(?:es)?|no\s+confirmed|n/a|null|nothing|unique)\b""")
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
        primaryModelId = "glass-finder-consensus-ai",
        primaryDisplayName = "Glass Finder AI • Strict 3-Tier Consensus"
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
        primaryDisplayName = "Glass Finder AI • Dual-Catalog Consensus"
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

private data class CloudAiQueryResult(
    val models: List<String>,
    val respondingAiName: String,
    val modelId: String,
    val confirmedNone: Boolean
)

/**
 * Fast, 3-Tier Tempered-Glass Compatibility Engine for Glass Finder by AAKIF:
 * - Zero API keys, zero tokens, and zero accounts required out of the box (< 1.5s local/catalog consensus).
 * - Tier 1: Meibo + NE-Minute Verified Factory Mold Consensus (matches both full query AND
 *   brand-stripped canonical query; trusts all siblings listed on verified factory molds).
 * - Tier 2: GSMArena "Known as" Rebrands + Strict Physical Dimension Lock (±0.20mm H, ±0.15mm W,
 *   matching Flat/Curved profile & cutout).
 * - Tier 3: Audited Offline Twin Aliases (`assets/model_aliases.json`).
 * - Optional Cloud AI Tier: When factory molds find no entry AND the user configured a free
 *   Google Gemini AI Studio (`gemini-2.5-flash`) or Groq (`llama-3.3-70b-versatile`) key in
 *   Settings -> Smart Search, queries that model directly and gates results via GSMArena dimensions.
 * - Fallback: Honest "EXACT MODEL ONLY • NO SHARED TWIN" state with 1-tap Gemini, ChatGPT,
 *   DeepSeek, and Claude launchers using the user's logged-in accounts.
 */
class AiResponseRepository(context: Context) {

    companion object {
        const val AI_NAME_THREE_SOURCE_FUSION = "Glass Finder AI • 3-Tier Consensus"
        const val AI_NAME_VERIFIED_TWIN = "Glass Finder AI • Verified Twin Engine"
        const val AI_NAME_DUAL_CATALOG = "Glass Finder AI • Factory Mold Consensus"
        const val AI_NAME_GEMINI_FLASH = "Gemini 2.5 Flash"
        const val AI_NAME_GROQ_LLAMA = "Groq • Llama 3.3 70B"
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

    /** Dedicated 5000ms client sharing the app's connection pool for optional user-key Cloud AI calls. */
    private val cloudAiClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .connectTimeout(CLOUD_AI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(CLOUD_AI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(CLOUD_AI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val responseCache = object : LruCache<String, AiCompatibilityResponse>(64) {}
    private val cloudAiCache = object : LruCache<String, CloudAiQueryResult>(64) {}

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
        cloudAiCache.evictAll()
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
        val dualCatalogModels: List<String>
    )

    /**
     * Executes the fast 3-Tier Compatibility Consensus Pipeline:
     * 1. Verified Factory Molds (Meibo + NE-Minute with brand-stripped matching & full mold trust)
     * 2. GSMArena "Known as" Rebrands & Strict Physical Dimension Lock (±0.20mm H, ±0.15mm W)
     * 3. Audited Offline Twin Aliases (`assets/model_aliases.json`)
     * + Optional Cloud AI Key Tier (Gemini 2.5 Flash / Groq Llama 3.3 70B) when configured in Settings
     * + Honest "EXACT MODEL ONLY • NO SHARED TWIN" card when no twin exists.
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
            AI_NAME_THREE_SOURCE_FUSION,
            "Checking factory molds, GSMArena specs & verified twins for \"$displayTarget\"..."
        )

        // Tier 3 (0ms): Audited Offline Twin Aliases (model_aliases.json)
        val rawStage1Twins = lookupVerifiedTwins(rawInput, normalized)
        val cachedHeroHint = if (!bypassCache) {
            gsmArenaRepository.findBestLocalSpec(displayTarget)
        } else {
            null
        }

        // Fast Parallel 3-Tier Local + Catalog + GSMArena Consensus (2500ms cap)
        val fusionBundle = withTimeoutOrNull(CONSENSUS_TIMEOUT_MS) {
            coroutineScope {
                val gsmSpecDeferred = async {
                    try {
                        gsmArenaRepository.getDeviceSpec(
                            query = displayTarget,
                            preferredDetailUrl = preferredGsmArenaUrl,
                            forceRefresh = bypassCache
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        cachedHeroHint
                    }
                }

                val shouldRunLiveCatalogs = preference != AiModelPreference.FLASH_LITE || rawStage1Twins.isEmpty()
                val dualCatalogDeferred = async {
                    if (shouldRunLiveCatalogs) {
                        val initialAliases = (rawStage1Twins + cachedHeroHint?.knownAsList().orEmpty()).distinct()
                        synthesizeFromDualCatalogsStrict(
                            searchedModel = displayTarget,
                            verifiedTwins = initialAliases,
                            bypassCache = bypassCache
                        )
                    } else {
                        emptyList()
                    }
                }

                val heroSpec = gsmSpecDeferred.await() ?: cachedHeroHint
                val gsmCompatibleSpecs = if (heroSpec != null) {
                    gsmArenaRepository.findCompatibleSpecs(heroSpec)
                } else {
                    emptyList()
                }
                val initialCatalogModels = dualCatalogDeferred.await()
                val liveRebrands = heroSpec?.knownAsList().orEmpty()
                val dualCatalogModels = if (
                    initialCatalogModels.isEmpty() &&
                    shouldRunLiveCatalogs &&
                    liveRebrands.isNotEmpty()
                ) {
                    synthesizeFromDualCatalogsStrict(
                        searchedModel = displayTarget,
                        verifiedTwins = (rawStage1Twins + liveRebrands).distinct(),
                        bypassCache = bypassCache
                    )
                } else {
                    initialCatalogModels
                }

                ConsensusFusionBundle(
                    heroSpec = heroSpec,
                    gsmCompatibleSpecs = gsmCompatibleSpecs,
                    dualCatalogModels = dualCatalogModels
                )
            }
        } ?: ConsensusFusionBundle(
            heroSpec = cachedHeroHint,
            gsmCompatibleSpecs = if (cachedHeroHint != null) {
                gsmArenaRepository.findCompatibleSpecs(cachedHeroHint)
            } else {
                emptyList()
            },
            dualCatalogModels = emptyList()
        )

        currentCoroutineContext().ensureActive()

        val heroSpec = fusionBundle.heroSpec
        val effectiveHeroModel = heroSpec?.model?.ifBlank { displayTarget } ?: displayTarget
        val gsmCompatibleSpecs = fusionBundle.gsmCompatibleSpecs
        val knownAsKeys = heroSpec?.knownAsList().orEmpty()
            .flatMap { SmartQueryEngine.equivalentModelKeys(it) }
            .toSet()

        // TASK 1: Verified Meibo & NE-Minute factory molds are TRUSTED directly (never dropped by
        // blanket suffix rules or tight dimension cutoffs).
        val trustedCatalogModels = fusionBundle.dualCatalogModels
        val validatedTwins = filterModelsByPhysicalLock(
            models = rawStage1Twins,
            heroSpec = heroSpec,
            allowSameDisplayFactoryMold = true
        )

        // GSMArena "Known as" rebrands are trusted; dimension-locked Room matches still enforce
        // strict suffix isolation so unverified M01 vs M01s never mix.
        val gsmModelNames = gsmCompatibleSpecs
            .map { it.model }
            .filterNot { SmartQueryEngine.areExactSameModel(effectiveHeroModel, it) }
            .filter { cand ->
                val isOfficialRebrand = SmartQueryEngine.equivalentModelKeys(cand).any { it in knownAsKeys }
                isOfficialRebrand || !SmartQueryEngine.hasSeriesVariantConflict(effectiveHeroModel, cand)
            }

        val excludedKeys = heroSpec?.excludedModelKeys().orEmpty()

        // Optional Cloud AI Key Tier: ONLY when factory molds found no entry (and no GSMArena/alias
        // twins matched) AND the user saved a free Gemini or Groq API key in Settings -> Smart Search.
        var cloudAiResult: CloudAiQueryResult? = null
        var validatedCloudAiModels: List<String> = emptyList()

        val hasLocalOrCatalogTwins = trustedCatalogModels.isNotEmpty() ||
            gsmModelNames.isNotEmpty() ||
            validatedTwins.isNotEmpty()

        if (!hasLocalOrCatalogTwins) {
            val (customProvider, customKey) = try {
                themePreferences.getCustomAiOverride()
            } catch (_: Throwable) {
                "none" to ""
            }
            if (customKey.isNotBlank() && (customProvider == "gemini" || customProvider == "groq")) {
                cloudAiResult = queryConfiguredCloudAi(
                    provider = customProvider,
                    apiKey = customKey,
                    searchedModel = effectiveHeroModel,
                    bypassCache = bypassCache,
                    onStageChanged = onStageChanged
                )
                if (cloudAiResult != null && cloudAiResult.models.isNotEmpty()) {
                    validatedCloudAiModels = filterCloudAiWithPhysicalGuardrail(
                        candidates = cloudAiResult.models,
                        searchedModel = effectiveHeroModel,
                        heroSpec = heroSpec
                    )
                }
            }
        }

        currentCoroutineContext().ensureActive()

        val allMergedNames = mergeConsensusModels(
            orderedLayers = listOf(
                trustedCatalogModels,
                gsmModelNames,
                validatedTwins,
                validatedCloudAiModels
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

        // HONEST "EXACT MODEL ONLY • NO SHARED TWIN" STATE — ZERO HALLUCINATION
        if (filteredNames.isEmpty()) {
            val respondingName = cloudAiResult?.respondingAiName ?: AI_NAME_EXACT_FIT
            val respondingId = cloudAiResult?.modelId ?: "exact-fit-lock"
            val exactHint = buildExactFitOnlyHint(effectiveHeroModel, heroSpec)
            val exactSources = ArrayList<String>(3).apply {
                if (heroSpec != null) add("GSMArena Spec")
                if (cloudAiResult != null) add(cloudAiResult.respondingAiName)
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

        val activeSources = ArrayList<String>(4).apply {
            if (trustedCatalogModels.isNotEmpty()) add("Mold")
            if (heroSpec != null || gsmCompatibleSpecs.isNotEmpty()) add("Spec")
            if (validatedTwins.isNotEmpty()) add("Twin")
            if (validatedCloudAiModels.isNotEmpty()) add("Cloud AI")
        }

        val specByKey = HashMap<String, DeviceSpecEntity>().apply {
            heroSpec?.let { put(it.modelKey, it) }
            gsmCompatibleSpecs.forEach { put(it.modelKey, it) }
        }
        val twinKeySet = validatedTwins.map { SmartQueryEngine.normalizeModelKeyForMatch(it) }.toSet()
        val gsmKeySet = gsmCompatibleSpecs.map { it.modelKey }.toSet()
        val cloudAiKeySet = validatedCloudAiModels.map { SmartQueryEngine.normalizeModelKeyForMatch(it) }.toSet()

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
            cloudAiKeySet = cloudAiKeySet
        )

        val masterImage = matchedItems.firstOrNull { it.modelKey == masterKey }?.imageUrl
            ?: heroSpec?.imageUrl.orEmpty()

        val engineSubtitle = when {
            trustedCatalogModels.isNotEmpty() && heroSpec != null -> "Factory Mold + Spec Consensus"
            trustedCatalogModels.isNotEmpty() -> "Factory Mold Consensus"
            validatedCloudAiModels.isNotEmpty() && cloudAiResult != null -> cloudAiResult.respondingAiName
            heroSpec != null && gsmModelNames.isNotEmpty() -> "GSMArena Spec + Rebrand Match"
            validatedTwins.isNotEmpty() -> "Verified Twin Match"
            else -> "3-Tier Consensus"
        }
        val stageTag = activeSources.joinToString(" + ").ifBlank { "VERIFIED" }

        val resp = AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = effectiveHeroModel,
            respondingAiName = engineSubtitle,
            respondingModelId = cloudAiResult?.modelId ?: "consensus-engine-3tier",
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
    // OPTIONAL CLOUD AI KEY TIER (GOOGLE GEMINI 2.5 FLASH / GROQ LLAMA 3.3 70B)
    // =========================================================================

    private suspend fun queryConfiguredCloudAi(
        provider: String,
        apiKey: String,
        searchedModel: String,
        bypassCache: Boolean,
        onStageChanged: (stageAiName: String, stageSubtitle: String) -> Unit
    ): CloudAiQueryResult? {
        val modelKey = SmartQueryEngine.normalizeModelKeyForMatch(searchedModel)
        if (modelKey.length < 2) return null
        val cacheKey = "$provider|$modelKey"

        if (!bypassCache) {
            cloudAiCache.get(cacheKey)?.let { return it }
        }

        val userPrompt = "Find exact tempered glass matching phone models for: $searchedModel"
        val result = when (provider) {
            "gemini" -> {
                onStageChanged(
                    AI_NAME_GEMINI_FLASH,
                    "Querying $AI_NAME_GEMINI_FLASH for exact twins of \"$searchedModel\"..."
                )
                val reply = postGeminiGenerateContent(apiKey, CLOUD_AI_SYSTEM_PROMPT, userPrompt)
                if (!reply.isNullOrBlank()) {
                    parseCloudAiReply(
                        rawReply = reply,
                        searchedModel = searchedModel,
                        aiName = AI_NAME_GEMINI_FLASH,
                        modelId = "gemini-2.5-flash"
                    )
                } else {
                    null
                }
            }
            "groq" -> {
                onStageChanged(
                    AI_NAME_GROQ_LLAMA,
                    "Querying $AI_NAME_GROQ_LLAMA for exact twins of \"$searchedModel\"..."
                )
                val reply = postChatCompletion(
                    url = GROQ_CHAT_COMPLETIONS_URL,
                    model = "llama-3.3-70b-versatile",
                    systemPrompt = CLOUD_AI_SYSTEM_PROMPT,
                    userPrompt = userPrompt,
                    bearerToken = apiKey
                )
                if (!reply.isNullOrBlank()) {
                    parseCloudAiReply(
                        rawReply = reply,
                        searchedModel = searchedModel,
                        aiName = AI_NAME_GROQ_LLAMA,
                        modelId = "llama-3.3-70b-versatile"
                    )
                } else {
                    null
                }
            }
            else -> null
        }

        if (result != null) {
            cloudAiCache.put(cacheKey, result)
        }
        return result
    }

    private suspend fun postChatCompletion(
        url: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        bearerToken: String
    ): String? = withTimeoutOrNull(CLOUD_AI_TIMEOUT_MS + 400L) {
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
            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json, text/plain;q=0.9")
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Authorization", "Bearer $bearerToken")
                .build()

            cloudAiClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withTimeoutOrNull null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isBlank()) return@withTimeoutOrNull null
                extractTextFromAiBody(body)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(AI_REPO_TAG, "Cloud AI POST skipped ($url / $model): ${t.message}")
            null
        }
    }

    private suspend fun postGeminiGenerateContent(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String
    ): String? = withTimeoutOrNull(CLOUD_AI_TIMEOUT_MS + 400L) {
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
            cloudAiClient.newCall(req).execute().use { resp ->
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
            Log.d(AI_REPO_TAG, "Gemini 2.5 Flash request skipped: ${t.message}")
            null
        }
    }

    private fun extractTextFromAiBody(body: String): String? {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return null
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

    private fun parseCloudAiReply(
        rawReply: String,
        searchedModel: String,
        aiName: String,
        modelId: String
    ): CloudAiQueryResult {
        val withoutThink = rawReply.replace(Regex("""(?is)<think>.*?</think>"""), " ").trim()
        if (withoutThink.isBlank() || NONE_REPLY_REGEX.containsMatchIn(withoutThink)) {
            return CloudAiQueryResult(
                models = emptyList(),
                respondingAiName = aiName,
                modelId = modelId,
                confirmedNone = true
            )
        }

        val parsed = ArrayList<String>(10)
        val seen = HashSet<String>()
        for (rawLine in withoutThink.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (NONE_REPLY_REGEX.containsMatchIn(trimmed)) {
                return CloudAiQueryResult(
                    models = emptyList(),
                    respondingAiName = aiName,
                    modelId = modelId,
                    confirmedNone = true
                )
            }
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

        return CloudAiQueryResult(
            models = parsed,
            respondingAiName = aiName,
            modelId = modelId,
            confirmedNone = parsed.isEmpty()
        )
    }

    /**
     * Mandatory GSMArena Physical Guardrail applied concurrently to every external Cloud AI candidate:
     * - Enforces strict suffix isolation (`M01` vs `M01s`, `T5` vs `T5x`, `A10` vs `A10s`).
     * - Verifies GSMArena dimensions (<= 0.04" diagonal, <= 0.25mm H/W, exact Flat/Curved).
     */
    private suspend fun filterCloudAiWithPhysicalGuardrail(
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
        cloudAiKeySet: Set<String>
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
                key in cloudAiKeySet -> "Cloud AI Verified"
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
     * Builds fast non-destructive queries including BOTH the full normalized model (e.g. "Redmi Note 5")
     * AND the brand-stripped canonical model (e.g. "Note 5") so catalogs indexed without the brand
     * prefix (like Meibo's W-RM22: "NOTE 5", "NOTE 5 AI DUAL CAMERA", ...) are always discovered.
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

        val noBrand = SmartQueryEngine.dropLeadingBrand(core).trim()
        if (!noBrand.equals(core, ignoreCase = true) && noBrand.length >= 3 && noBrand.any { it.isDigit() }) {
            queries.add(noBrand)
        }

        if (queries.size < 3) {
            SmartQueryEngine.generateSpacingVariants(core).firstOrNull()?.let { variant ->
                if (variant.length >= 3) queries.add(variant)
            }
        }
        return queries.take(3)
    }

    /**
     * Tier 1: Runs fast Meibo and NE-Minute lookups concurrently using BOTH full & brand-stripped
     * queries and trusts ALL sibling models inside any verified factory mold that lists the target
     * (by full model, brand-stripped exact whole-model match, or GSMArena "Known as" alias).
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

        val meiboDeferred = async {
            withTimeoutOrNull(CATALOG_SOURCE_TIMEOUT_MS) {
                fetchDirectMeiboMolds(
                    queries = fastQueries,
                    searchedModel = searchedModel,
                    verifiedTwins = verifiedTwins,
                    targetKeys = targetKeys,
                    searchedBrand = searchedBrand,
                    bypassCache = bypassCache
                )
            }.orEmpty()
        }

        val neMinuteDeferred = async {
            withTimeoutOrNull(CATALOG_SOURCE_TIMEOUT_MS) {
                fetchDirectNeMinuteMolds(
                    queries = fastQueries,
                    searchedModel = searchedModel,
                    verifiedTwins = verifiedTwins,
                    targetKeys = targetKeys,
                    searchedBrand = searchedBrand,
                    bypassCache = bypassCache
                )
            }.orEmpty()
        }

        val meiboMoldGroups = meiboDeferred.await()
        val neMinuteMoldGroups = neMinuteDeferred.await()

        data class MoldConsensusEntry(val label: String, val score: Int, val sourcesMask: Int, val moldCount: Int)
        val scoreMap = LinkedHashMap<String, MoldConsensusEntry>()

        // Verified Factory Molds that explicitly list the searched model are ACCEPTED WITH ALL
        // SIBLING MODELS INTACT — never rejected by blanket suffix/tier rules!
        fun recordFromVerifiedMold(moldModels: List<String>, baseWeight: Int, sourceBit: Int) {
            for (cleaned in moldModels) {
                val candKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
                if (candKey.length < 2) continue
                if (SmartQueryEngine.areExactSameModel(searchedModel, cleaned)) continue
                if (SmartQueryEngine.matchesWholeModelOrStrippedForMold(
                        entryText = cleaned,
                        fullModel = searchedModel,
                        aliases = emptyList(),
                        cardMentionsCompatibleBrand = true
                    ) && !cleaned.contains("AI", ignoreCase = true) && !cleaned.contains("Camera", ignoreCase = true)
                ) {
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
        searchedModel: String,
        verifiedTwins: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        bypassCache: Boolean
    ): List<List<String>> = coroutineScope {
        // Query BOTH full query ("Redmi Note 5") and brand-stripped ("Note 5") in parallel so
        // catalog entries like W-RM22 ("NOTE 5", "RM S2", ...) are never skipped by early exit.
        val productBatches = queries.map { q ->
            async {
                try {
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
            }
        }.awaitAll()

        val seenProductIds = HashSet<String>()
        val verifiedMolds = ArrayList<List<String>>()
        for (batch in productBatches) {
            for (product in batch.take(20)) {
                val pid = product.id.ifBlank { product.title }
                if (!seenProductIds.add(pid)) continue

                val rawEntries = if (product.mobiles.isNotEmpty()) {
                    product.mobiles.flatMap { splitCatalogEntry(it) }
                } else {
                    splitCatalogEntry(product.title)
                }
                val cleanedEntries = cleanAndDeduplicateMoldEntries(rawEntries, product.title)
                if (moldContainsTarget(
                        cleanedMoldEntries = cleanedEntries,
                        rawMoldEntries = rawEntries,
                        cardTitle = product.title,
                        searchedModel = searchedModel,
                        verifiedTwins = verifiedTwins,
                        targetKeys = targetKeys,
                        searchedBrand = searchedBrand
                    )
                ) {
                    verifiedMolds.add(cleanedEntries)
                    if (verifiedMolds.size >= 8) break
                }
            }
            if (verifiedMolds.size >= 8) break
        }
        verifiedMolds
    }

    private suspend fun fetchDirectNeMinuteMolds(
        queries: List<String>,
        searchedModel: String,
        verifiedTwins: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        bypassCache: Boolean
    ): List<List<String>> = coroutineScope {
        val itemBatches = queries.map { q ->
            async {
                try {
                    neMinuteScraper.scrapeProductModels(keyword = q, bypassCache = bypassCache)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(AI_REPO_TAG, "Fast NE-Minute lookup skipped for '$q': ${t.message}")
                    emptyList()
                }
            }
        }.awaitAll()

        val seenItemKeys = HashSet<String>()
        val verifiedMolds = ArrayList<List<String>>()
        for (batch in itemBatches) {
            for (item in batch.take(18)) {
                val ikey = "${item.title}|${item.type}|${item.imageUrl}"
                if (!seenItemKeys.add(ikey)) continue

                val candidateGroups = if (item.deviceGroups.isNotEmpty()) {
                    item.deviceGroups.map { it.devices }
                } else {
                    listOf(item.compatibleDevices)
                }
                for (rawGroup in candidateGroups) {
                    val splitParts = rawGroup.flatMap { splitCatalogEntry(it) }
                    val cleanedEntries = cleanAndDeduplicateMoldEntries(splitParts, item.title)
                    if (moldContainsTarget(
                            cleanedMoldEntries = cleanedEntries,
                            rawMoldEntries = splitParts,
                            cardTitle = item.title,
                            searchedModel = searchedModel,
                            verifiedTwins = verifiedTwins,
                            targetKeys = targetKeys,
                            searchedBrand = searchedBrand
                        )
                    ) {
                        verifiedMolds.add(cleanedEntries)
                        if (verifiedMolds.size >= 8) break
                    }
                }
                if (verifiedMolds.size >= 8) break
            }
            if (verifiedMolds.size >= 8) break
        }
        verifiedMolds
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
     * Whole-Model Mold Membership Check against BOTH full normalized model ("REDMI NOTE 5"),
     * brand-stripped canonical model ("NOTE 5" -> matches "NOTE 5" and "NOTE 5 AI DUAL CAMERA",
     * blocks "NOTE 50" & "NOTE 15"), AND GSMArena "Known as" / verified twin aliases.
     */
    private fun moldContainsTarget(
        cleanedMoldEntries: List<String>,
        rawMoldEntries: List<String>,
        cardTitle: String,
        searchedModel: String,
        verifiedTwins: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?
    ): Boolean {
        if (cleanedMoldEntries.isEmpty() || targetKeys.isEmpty()) return false

        val searchedFamily = SmartQueryEngine.brandFamilyGroup(searchedBrand)
        val titleFamily = SmartQueryEngine.brandFamilyGroup(
            extractLeadingBrandToken(SmartQueryEngine.normalizeCatalogModelLabel(cardTitle))
        )
        val hasCompatibleBrandContext = searchedFamily != null && (
            titleFamily == searchedFamily ||
                cleanedMoldEntries.any {
                    SmartQueryEngine.brandFamilyGroup(extractLeadingBrandToken(it)) == searchedFamily
                } ||
                cardTitle.lowercase(Locale.ROOT).contains("w-rm") ||
                cardTitle.lowercase(Locale.ROOT).contains("rm")
            )

        // 1. Check cleaned entries
        for (entry in cleanedMoldEntries) {
            val entryKeys = SmartQueryEngine.equivalentModelKeys(entry)
            if (entryKeys.any { it in targetKeys }) return true
            if (SmartQueryEngine.matchesWholeModelOrStrippedForMold(
                    entryText = entry,
                    fullModel = searchedModel,
                    aliases = verifiedTwins,
                    cardMentionsCompatibleBrand = hasCompatibleBrandContext
                )
            ) {
                return true
            }
        }

        // 2. Fallback check against raw entries in case brand prefix expansion helps
        for (raw in rawMoldEntries) {
            if (SmartQueryEngine.matchesWholeModelOrStrippedForMold(
                    entryText = raw,
                    fullModel = searchedModel,
                    aliases = verifiedTwins,
                    cardMentionsCompatibleBrand = hasCompatibleBrandContext
                )
            ) {
                return true
            }
        }
        return false
    }

    private fun cleanAndDeduplicateMoldEntries(
        rawEntries: List<String>,
        cardTitle: String
    ): List<String> {
        val out = ArrayList<String>(rawEntries.size)
        val labelByKey = LinkedHashMap<String, String>()
        val titleBrand = extractLeadingBrandToken(SmartQueryEngine.normalizeCatalogModelLabel(cardTitle))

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
            if (key.length < 2) continue
            val existing = labelByKey[key]
            if (existing == null) {
                labelByKey[key] = labeled
            } else {
                labelByKey[key] = chooseCleanerLabel(existing, labeled)
            }
        }
        out.addAll(labelByKey.values)
        return out
    }

    private fun containsAnyBrandOrDistinctLine(label: String): Boolean {
        val lower = label.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false
        val tokens = lower.split(Regex("""[\s\-/+]+""")).filter { it.isNotEmpty() }
        val knownNonBrandlessTokens = setOf(
            "iqoo", "nothing", "cmf", "phone", "moto", "motorola", "mt", "redmi", "poco",
            "xiaomi", "mi", "rm", "note", "realme", "narzo", "oppo", "reno", "find",
            "oneplus", "nord", "samsung", "galaxy", "honor", "huawei", "mate", "nova",
            "iphone", "ipad", "apple", "google", "pixel", "tecno", "spark", "camon",
            "pova", "infinix", "itel", "nokia", "hmd", "lava", "sony", "xperia",
            "asus", "rog", "lenovo", "nubia", "zte", "meizu", "vivo"
        )
        return tokens.any { it in knownNonBrandlessTokens }
    }

    private fun extractLeadingBrandToken(label: String): String? {
        val lower = label.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return null
        val firstWord = lower.substringBefore(' ')
        return when (firstWord) {
            "honor", "huawei", "xiaomi", "redmi", "mi", "rm", "poco", "samsung", "galaxy",
            "vivo", "iqoo", "oppo", "realme", "oneplus", "motorola", "moto", "mt",
            "tecno", "infinix", "itel", "iphone", "ipad", "apple", "google", "pixel",
            "nothing", "cmf", "nokia", "meizu", "nubia", "zte", "lenovo", "lava", "asus", "sony", "hmd" ->
                when (firstWord) {
                    "galaxy" -> "samsung"
                    "moto", "mt" -> "motorola"
                    "rm" -> "redmi"
                    "mi" -> "xiaomi"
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
        if (canonical.length < 2 || canonical.length > 44) return null
        if (!canonical.any { it.isLetter() || it.isDigit() }) return null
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
}
