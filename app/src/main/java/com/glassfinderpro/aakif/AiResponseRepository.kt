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
private const val CONSENSUS_TIMEOUT_MS = 3_500L
private const val CATALOG_SOURCE_TIMEOUT_MS = 3_000L
private const val GEMINI_TIMEOUT_MS = 8_000L
private const val CLOUD_AI_TIMEOUT_MS = 8_000L
private const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private const val GROQ_CHAT_COMPLETIONS_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val GEMINI_MODELS_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"
private const val GEMINI_GENERATE_ENDPOINT_TEMPLATE =
    "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent"

private val GEMINI_MODEL_CASCADE = listOf(
    "gemini-2.5-flash" to "Gemini 2.5 Flash • Real-Time Search",
    "gemini-2.5-flash-lite" to "Gemini 2.5 Flash-Lite • Real-Time Search",
    "gemini-2.0-flash" to "Gemini 2.0 Flash • Real-Time Search"
)

private const val CLOUD_AI_SYSTEM_PROMPT =
    "You are a mobile tempered glass compatibility expert. Only output confirmed identical screen-size and cutout twin phone models as a plain bullet list (- Brand Model). If no other phone shares the exact same front glass dimensions and camera notch/cutout, reply ONLY with: NONE. Never guess or mix different screen sizes or suffix variants (such as M01 5.7\" vs M01s 6.2\" or T5 vs T5x)."

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private val SLASH_SPLIT_REGEX = Regex(
    """\s*(?:[/|,;\n\r、，／]|(?:\+(?!\s*(?:$|[,/|;\n\r、，／)\]]|5g\b|4g\b|lte\b|nfc\b))))+\s*""",
    RegexOption.IGNORE_CASE
)
private val GLASS_NOISE_REGEX = Regex(
    """(?i)\b(tempered|glass|screen|protector|guard|full\s*glue|full[- ]?cover|glue|uv|2\.5d|3d|5d|6d|9d|11d|21d|9h|hd\s*clear|hd|matte|privacy|anti[- ]?glare|anti[- ]?spy|esd|super\s*d|og|borderless|clear|black\s*border|curved\s*glass|curved|curve|flat|ceramic|hydrogel|soft|film|nano|prince|king\s*kong|kingkong|diamond|silk|0\.\d+\s*mm)\b"""
)
private val LEADING_FOR_NOISE_REGEX = Regex("""(?i)^(?:suitable\s+for|compatible\s+with|fits?\s+for|for)\s+""")
private val LEADING_SKU_PREFIX_REGEX = Regex("""(?i)^(?:w-[a-z0-9]+|ne-\d+[a-z0-9-]*)\s+""")
private val KNOWN_DIGITLESS_MODEL_REGEX = Regex(
    """(?i)\b(?:ipad\s+(?:pro|air|mini)|motorola\s+edge|galaxy\s+(?:fold|flip)|surface\s+(?:pro|go))\b"""
)
private val BULLET_PREFIX_REGEX = Regex("""^\s*(?:[-*•▪▸‣]+|\d+[.)])\s*""")
private val MARKDOWN_WRAPPER_REGEX = Regex("""[*_`]+""")
private val NONE_REPLY_REGEX = Regex("""(?i)^\s*(?:none|no\s+match(?:es)?|no\s+confirmed|n/a|null|nothing|unique)\b""")
private val MULTI_SPACE_REGEX = Regex("""\s+""")

enum class AiTabMode(
    val key: String,
    val label: String
) {
    SERVER_MERGE("SERVER_MERGE", "Server Merge"),
    GEMINI_REALTIME("GEMINI_REALTIME", "Gemini Real-Time");

    companion object {
        fun fromKey(raw: String?): AiTabMode =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: SERVER_MERGE
    }
}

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
        primaryDisplayName = "Server Merge (Meibo + NE-Minute)"
    ),
    FLASH_LITE(
        key = "flash_lite",
        shortLabel = "Fast",
        primaryModelId = "glass-finder-verified-twin",
        primaryDisplayName = "Server Merge • Verified Twin Fast"
    ),
    FLASH(
        key = "flash",
        shortLabel = "Deep",
        primaryModelId = "glass-finder-dual-catalog",
        primaryDisplayName = "Server Merge • Deep Dual-Catalog"
    );

    companion object {
        fun fromKey(raw: String?): AiModelPreference =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

@Immutable
data class GeminiKeyVerifyResult(
    val isSuccess: Boolean,
    val message: String,
    val activeModelId: String = "gemini-2.5-flash"
)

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
    val exactFitHint: String? = null,
    val aiTabMode: AiTabMode = AiTabMode.SERVER_MERGE,
    val isGroundedWithGoogleSearch: Boolean = false,
    val requiresGeminiSetup: Boolean = false
)

private data class CloudAiQueryResult(
    val models: List<String>,
    val respondingAiName: String,
    val modelId: String,
    val confirmedNone: Boolean,
    val isGroundedWithGoogleSearch: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Dual-Mode Tempered-Glass Compatibility Engine for Glass Finder by AAKIF:
 * 1. `Server Merge`: Free & instant 3-Tier Consensus (Meibo + NE-Minute factory molds with
 *    brand-stripped matching & full mold trust + GSMArena "Known as" & physical dimension lock +
 *    Audited local twin aliases).
 * 2. `Gemini Real-Time`: Google Gemini API cascade (`gemini-2.5-flash` -> `gemini-2.5-flash-lite` ->
 *    `gemini-2.0-flash`) with real-time Google Search grounding (`tools: [{"google_search": {}}]`),
 *    strict anti-hallucination prompt, and suffix-isolation filtering.
 */
class AiResponseRepository(context: Context) {

    companion object {
        const val AI_NAME_SERVER_MERGE = "Server Merge (Meibo + NE-Minute)"
        const val AI_NAME_THREE_SOURCE_FUSION = "Server Merge (Meibo + NE-Minute)"
        const val AI_NAME_VERIFIED_TWIN = "Server Merge (Meibo + NE-Minute)"
        const val AI_NAME_DUAL_CATALOG = "Server Merge (Meibo + NE-Minute)"
        const val AI_NAME_GEMINI_FLASH = "Gemini 2.5 Flash • Real-Time Search"
        const val AI_NAME_GEMINI_SETUP = "Gemini Real-Time • Setup Needed"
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

    /** Dedicated 8000ms client sharing the app's connection pool for Gemini Real-Time & Cloud AI. */
    private val cloudAiClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .connectTimeout(GEMINI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(GEMINI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(GEMINI_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val responseCache = object : LruCache<String, AiCompatibilityResponse>(96) {}
    private val cloudAiCache = object : LruCache<String, CloudAiQueryResult>(64) {}

    fun buildExternalAiPrompt(phoneModel: String): String {
        val norm = SmartQueryEngine.normalizeQueryForAi(phoneModel)
        val displayModel = norm.coreQuery.ifBlank { phoneModel.trim() }
        return "Find exact tempered glass matching phone models for: $displayModel. " +
            "Show only confirmed identical screen-size and cutout twin models in a bullet list. " +
            "If no shared twin exists, reply NONE. Never mix different variants or screen sizes."
    }

    fun getCachedResponse(
        query: String,
        preference: AiModelPreference,
        tabMode: AiTabMode = AiTabMode.SERVER_MERGE
    ): AiCompatibilityResponse? {
        val key = cacheKey(query, preference, tabMode)
        return responseCache.get(key)?.copy(fromCache = true)
    }

    fun clearCache() {
        responseCache.evictAll()
        cloudAiCache.evictAll()
    }

    fun clearGeminiCache() {
        val snapshot = responseCache.snapshot()
        snapshot.keys.forEach { k ->
            if (k.startsWith("${AiTabMode.GEMINI_REALTIME.key}|")) {
                responseCache.remove(k)
            }
        }
        val cloudSnap = cloudAiCache.snapshot()
        cloudSnap.keys.forEach { k ->
            if (k.startsWith("gemini")) {
                cloudAiCache.remove(k)
            }
        }
    }

    private fun cacheKey(
        query: String,
        preference: AiModelPreference,
        tabMode: AiTabMode = AiTabMode.SERVER_MERGE
    ): String {
        val norm = SmartQueryEngine.normalizeQueryForAi(query)
        val key = SmartQueryEngine.normalizeModelKeyForMatch(norm.coreQuery.ifBlank { query })
        return "${tabMode.key}|${preference.key}|$key"
    }

    private fun formatBulletList(models: List<String>): String =
        models.joinToString("\n") { "- $it" }

    private fun formatSpecSummary(heroSpec: DeviceSpecEntity?): String? = heroSpec?.let { spec ->
        val edge = if (spec.isCurved) "Curved" else "Flat"
        val sizePart = if (spec.displayInches > 4.0) {
            String.format(Locale.US, "%.2f\"", spec.displayInches).replace(".00\"", "\"")
        } else ""
        listOf(sizePart, edge, spec.formattedCutoutLabel()).filter { it.isNotBlank() }.joinToString(" • ")
    }

    private data class CatalogConsensusResult(
        val models: List<String>,
        val meiboKeys: Set<String>,
        val neMinuteKeys: Set<String>
    )

    private data class ConsensusFusionBundle(
        val heroSpec: DeviceSpecEntity?,
        val gsmCompatibleSpecs: List<DeviceSpecEntity>,
        val dualCatalogResult: CatalogConsensusResult
    )

    /**
     * Lightweight Gemini API key verification using `GET /v1beta/models` with `x-goog-api-key`.
     */
    suspend fun verifyGeminiApiKey(rawKey: String): GeminiKeyVerifyResult = withContext(Dispatchers.IO) {
        val trimmed = rawKey.trim()
        if (trimmed.length < 16) {
            return@withContext GeminiKeyVerifyResult(
                isSuccess = false,
                message = "Enter a valid Google AI Studio API key (starts with AIza...)"
            )
        }
        try {
            val req = Request.Builder()
                .url(GEMINI_MODELS_ENDPOINT)
                .get()
                .header("Accept", "application/json")
                .header("x-goog-api-key", trimmed)
                .build()
            cloudAiClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string()?.trim().orEmpty()
                if (resp.isSuccessful && body.contains("models", ignoreCase = true)) {
                    val detectedModel = when {
                        body.contains("gemini-2.5-flash-lite", ignoreCase = true) &&
                            !body.contains("gemini-2.5-flash\"", ignoreCase = true) -> "gemini-2.5-flash-lite"
                        body.contains("gemini-2.5-flash", ignoreCase = true) -> "gemini-2.5-flash"
                        else -> "gemini-2.0-flash"
                    }
                    GeminiKeyVerifyResult(
                        isSuccess = true,
                        message = "Verified • Gemini 2.5 Flash Ready",
                        activeModelId = detectedModel
                    )
                } else {
                    val apiErr = try {
                        JSONObject(body).optJSONObject("error")?.optString("message", "").orEmpty().trim()
                    } catch (_: Throwable) {
                        ""
                    }
                    val userMsg = when {
                        apiErr.contains("API key not valid", ignoreCase = true) ||
                            resp.code == 400 || resp.code == 401 || resp.code == 403 ->
                            apiErr.ifBlank { "Invalid Gemini API key — double-check and try again." }
                        else -> apiErr.ifBlank { "Verification failed (HTTP ${resp.code}). Please try again." }
                    }
                    GeminiKeyVerifyResult(isSuccess = false, message = userMsg)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            GeminiKeyVerifyResult(
                isSuccess = false,
                message = "Network error while verifying key: ${t.localizedMessage ?: "Check connection"}"
            )
        }
    }

    /**
     * Executes either:
     * - [AiTabMode.SERVER_MERGE]: Fast 3-Tier Consensus (Meibo + NE-Minute molds + GSMArena + Twins)
     * - [AiTabMode.GEMINI_REALTIME]: Google Gemini API cascade with real-time Google Search Grounding
     */
    suspend fun fetchCompatibilityResponse(
        phoneModel: String,
        preference: AiModelPreference,
        tabMode: AiTabMode = AiTabMode.SERVER_MERGE,
        bypassCache: Boolean = false,
        preferredGsmArenaUrl: String? = null,
        knownHeroSpec: DeviceSpecEntity? = null,
        onStageChanged: (stageAiName: String, stageSubtitle: String) -> Unit = { _, _ -> }
    ): AiCompatibilityResponse = withContext(Dispatchers.IO) {
        val rawInput = phoneModel.trim()
        val key = cacheKey(rawInput, preference, tabMode)

        if (!bypassCache) {
            responseCache.get(key)?.let { cached ->
                return@withContext cached.copy(fromCache = true)
            }
        }

        if (tabMode == AiTabMode.GEMINI_REALTIME) {
            return@withContext fetchGeminiRealTimeResponse(
                rawInput = rawInput,
                preference = preference,
                cacheKey = key,
                bypassCache = bypassCache,
                preferredGsmArenaUrl = preferredGsmArenaUrl,
                knownHeroSpec = knownHeroSpec,
                onStageChanged = onStageChanged
            )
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
        val cachedHeroHint = knownHeroSpec ?: if (!bypassCache) {
            gsmArenaRepository.findBestLocalSpec(displayTarget)
        } else {
            null
        }

        // Fast Parallel 3-Tier Local + Catalog + GSMArena Consensus
        val fusionBundle = withTimeoutOrNull(CONSENSUS_TIMEOUT_MS) {
            coroutineScope {
                val gsmSpecDeferred = async {
                    if (knownHeroSpec != null && knownHeroSpec.hasValidDimensions() && !bypassCache) {
                        return@async knownHeroSpec
                    }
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
                        CatalogConsensusResult(emptyList(), emptySet(), emptySet())
                    }
                }

                val heroSpec = gsmSpecDeferred.await() ?: cachedHeroHint
                val gsmCompatibleSpecs = if (heroSpec != null) {
                    gsmArenaRepository.findCompatibleSpecs(heroSpec)
                } else {
                    emptyList()
                }
                val initialCatalogResult = dualCatalogDeferred.await()
                val liveRebrands = heroSpec?.knownAsList().orEmpty()
                val dualCatalogResult = if (
                    initialCatalogResult.models.isEmpty() &&
                    shouldRunLiveCatalogs &&
                    liveRebrands.isNotEmpty()
                ) {
                    synthesizeFromDualCatalogsStrict(
                        searchedModel = displayTarget,
                        verifiedTwins = (rawStage1Twins + liveRebrands).distinct(),
                        bypassCache = bypassCache
                    )
                } else {
                    initialCatalogResult
                }

                ConsensusFusionBundle(
                    heroSpec = heroSpec,
                    gsmCompatibleSpecs = gsmCompatibleSpecs,
                    dualCatalogResult = dualCatalogResult
                )
            }
        } ?: ConsensusFusionBundle(
            heroSpec = cachedHeroHint,
            gsmCompatibleSpecs = if (cachedHeroHint != null) {
                gsmArenaRepository.findCompatibleSpecs(cachedHeroHint)
            } else {
                emptyList()
            },
            dualCatalogResult = CatalogConsensusResult(emptyList(), emptySet(), emptySet())
        )

        currentCoroutineContext().ensureActive()

        val heroSpec = fusionBundle.heroSpec
        val effectiveHeroModel = heroSpec?.model?.ifBlank { displayTarget } ?: displayTarget
        val gsmCompatibleSpecs = fusionBundle.gsmCompatibleSpecs
        val knownAsKeys = heroSpec?.knownAsList().orEmpty()
            .flatMap { SmartQueryEngine.equivalentModelKeys(it) }
            .toSet()

        // Verified Meibo & NE-Minute factory molds are TRUSTED directly (never dropped by
        // blanket suffix rules or tight dimension cutoffs).
        val trustedCatalogModels = fusionBundle.dualCatalogResult.models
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

        val specSummary = formatSpecSummary(heroSpec)
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        // HONEST "EXACT MODEL ONLY • NO SHARED TWIN" STATE — ZERO HALLUCINATION
        if (filteredNames.isEmpty()) {
            val respondingName = cloudAiResult?.respondingAiName ?: AI_NAME_SERVER_MERGE
            val respondingId = cloudAiResult?.modelId ?: "server-merge-exact-fit"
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
                exactFitHint = exactHint,
                aiTabMode = AiTabMode.SERVER_MERGE,
                isGroundedWithGoogleSearch = cloudAiResult?.isGroundedWithGoogleSearch == true,
                requiresGeminiSetup = false
            )
            responseCache.put(key, resp)
            return@withContext resp
        }

        val meiboMatchedKeys = fusionBundle.dualCatalogResult.meiboKeys
        val neMinuteMatchedKeys = fusionBundle.dualCatalogResult.neMinuteKeys
        val activeSources = ArrayList<String>(4).apply {
            if (meiboMatchedKeys.isNotEmpty() || neMinuteMatchedKeys.isNotEmpty()) {
                if (meiboMatchedKeys.isNotEmpty()) add("Meibo")
                if (neMinuteMatchedKeys.isNotEmpty()) add("NE-Minute")
            } else if (trustedCatalogModels.isNotEmpty()) {
                add("Mold")
            }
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
            cloudAiKeySet = cloudAiKeySet,
            meiboMoldKeys = meiboMatchedKeys,
            neMinuteMoldKeys = neMinuteMatchedKeys
        )

        val masterImage = matchedItems.firstOrNull { it.modelKey == masterKey }?.imageUrl
            ?: heroSpec?.imageUrl.orEmpty()

        val engineSubtitle = when {
            validatedCloudAiModels.isNotEmpty() && cloudAiResult != null -> cloudAiResult.respondingAiName
            else -> AI_NAME_SERVER_MERGE
        }
        val stageTag = activeSources.joinToString(" + ").ifBlank { "VERIFIED" }

        val resp = AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = effectiveHeroModel,
            respondingAiName = engineSubtitle,
            respondingModelId = cloudAiResult?.modelId ?: "server-merge-3tier",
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
            exactFitHint = null,
            aiTabMode = AiTabMode.SERVER_MERGE,
            isGroundedWithGoogleSearch = cloudAiResult?.isGroundedWithGoogleSearch == true,
            requiresGeminiSetup = false
        )
        responseCache.put(key, resp)
        resp
    }

    /**
     * Direct Catalog Synthesis for `Server Merge (Meibo + NE-Minute)`:
     * Synthesizes compatible twin models directly from the live Meibo and NE-Minute product cards
     * already loaded for the active query so `Server Merge` never reports "No confirmed shared glass
     * twin found" when matching cards are visible in the Meibo / NE-Minute tabs below.
     */
    suspend fun synthesizeFromCatalogs(
        phoneModel: String,
        meiboResults: List<ProductItem>,
        neMinuteResults: List<NEMinuteItem>,
        preference: AiModelPreference = AiModelPreference.AUTO,
        knownHeroSpec: DeviceSpecEntity? = null,
        existingResponse: AiCompatibilityResponse? = null,
        elapsedMs: Long = 0L
    ): AiCompatibilityResponse? = withContext(Dispatchers.IO) {
        val rawInput = phoneModel.trim()
        if (rawInput.isEmpty()) return@withContext null
        if (meiboResults.isEmpty() && neMinuteResults.isEmpty()) return@withContext null

        val startMs = System.currentTimeMillis()
        val normalized = SmartQueryEngine.normalizeQueryForAi(rawInput)
        val displayTarget = normalized.coreQuery.ifBlank { normalized.correctedQuery.ifBlank { rawInput } }
        SmartQueryEngine.ensureBundledAliasesLoaded(appContext)

        val heroSpec = knownHeroSpec ?: existingResponse?.heroSpec ?: gsmArenaRepository.findBestLocalSpec(displayTarget)
        val effectiveHeroModel = heroSpec?.model?.ifBlank { displayTarget } ?: displayTarget

        val rawStage1Twins = lookupVerifiedTwins(rawInput, normalized)
        val liveRebrands = heroSpec?.knownAsList().orEmpty()
        val allVerifiedAliases = (rawStage1Twins + liveRebrands).distinct()

        val targetKeys = LinkedHashSet<String>().apply {
            addAll(buildStrictTargetKeys(effectiveHeroModel, allVerifiedAliases))
            addAll(SmartQueryEngine.equivalentModelKeys(displayTarget))
            addAll(SmartQueryEngine.equivalentModelKeys(rawInput))
        }
        val searchedBrand = extractLeadingBrandToken(effectiveHeroModel)
            ?: extractLeadingBrandToken(displayTarget)

        val meiboMoldGroups = extractMoldsFromMeiboProducts(
            products = meiboResults,
            searchedModel = effectiveHeroModel,
            verifiedTwins = allVerifiedAliases,
            targetKeys = targetKeys,
            searchedBrand = searchedBrand
        )
        val neMinuteMoldGroups = extractMoldsFromNeMinuteItems(
            items = neMinuteResults,
            searchedModel = effectiveHeroModel,
            verifiedTwins = allVerifiedAliases,
            targetKeys = targetKeys,
            searchedBrand = searchedBrand
        )

        val catalogResult = buildCatalogConsensusResult(
            searchedModel = effectiveHeroModel,
            rawInputModel = displayTarget,
            meiboMoldGroups = meiboMoldGroups,
            neMinuteMoldGroups = neMinuteMoldGroups
        )

        if (catalogResult.models.isEmpty()) {
            return@withContext null
        }

        val gsmCompatibleSpecs = if (heroSpec != null) {
            gsmArenaRepository.findCompatibleSpecs(heroSpec)
        } else {
            emptyList()
        }
        val knownAsKeys = liveRebrands
            .flatMap { SmartQueryEngine.equivalentModelKeys(it) }
            .toSet()

        val validatedTwins = filterModelsByPhysicalLock(
            models = rawStage1Twins,
            heroSpec = heroSpec,
            allowSameDisplayFactoryMold = true
        )
        val gsmModelNames = gsmCompatibleSpecs
            .map { it.model }
            .filterNot { SmartQueryEngine.areExactSameModel(effectiveHeroModel, it) }
            .filter { cand ->
                val isOfficialRebrand = SmartQueryEngine.equivalentModelKeys(cand).any { it in knownAsKeys }
                isOfficialRebrand || !SmartQueryEngine.hasSeriesVariantConflict(effectiveHeroModel, cand)
            }
        val existingExtraModels = existingResponse
            ?.takeIf { !it.isExactFitOnly }
            ?.matchedModels
            .orEmpty()

        val allMergedNames = mergeConsensusModels(
            orderedLayers = listOf(
                catalogResult.models,
                gsmModelNames,
                validatedTwins,
                existingExtraModels
            ),
            searchedModel = effectiveHeroModel,
            limit = 20
        ).filterNot { candidate ->
            SmartQueryEngine.areExactSameModel(displayTarget, candidate)
        }

        val excludedKeys = heroSpec?.excludedModelKeys().orEmpty()
        val filteredNames = allMergedNames.filterNot {
            SmartQueryEngine.normalizeModelKeyForMatch(it) in excludedKeys
        }
        if (filteredNames.isEmpty()) {
            return@withContext null
        }

        val excludedCount = (allMergedNames.size - filteredNames.size).coerceAtLeast(0)
        val specSummary = formatSpecSummary(heroSpec) ?: existingResponse?.specSummary
        val latency = if (elapsedMs > 0L) {
            elapsedMs
        } else {
            (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        }

        val activeSources = ArrayList<String>(4).apply {
            if (catalogResult.meiboKeys.isNotEmpty()) add("Meibo")
            if (catalogResult.neMinuteKeys.isNotEmpty()) add("NE-Minute")
            if (heroSpec != null || gsmCompatibleSpecs.isNotEmpty()) add("Spec")
            if (validatedTwins.isNotEmpty()) add("Twin")
        }

        val specByKey = HashMap<String, DeviceSpecEntity>().apply {
            heroSpec?.let { put(it.modelKey, it) }
            gsmCompatibleSpecs.forEach { put(it.modelKey, it) }
        }
        val twinKeySet = validatedTwins.map { SmartQueryEngine.normalizeModelKeyForMatch(it) }.toSet()
        val gsmKeySet = gsmCompatibleSpecs.map { it.modelKey }.toSet()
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
            cloudAiKeySet = emptySet(),
            meiboMoldKeys = catalogResult.meiboKeys,
            neMinuteMoldKeys = catalogResult.neMinuteKeys
        )
        val masterImage = matchedItems.firstOrNull { it.modelKey == masterKey }?.imageUrl
            ?: heroSpec?.imageUrl.orEmpty()

        val resp = AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = effectiveHeroModel,
            respondingAiName = AI_NAME_SERVER_MERGE,
            respondingModelId = "server-merge-catalog-synthesis",
            matchedModels = filteredNames,
            rawText = formatBulletList(filteredNames),
            latencyMs = latency,
            stageTag = activeSources.joinToString(" + ").ifBlank { "Meibo + NE-Minute" },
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
            exactFitHint = null,
            aiTabMode = AiTabMode.SERVER_MERGE,
            isGroundedWithGoogleSearch = false,
            requiresGeminiSetup = false
        )
        responseCache.put(cacheKey(rawInput, preference, AiTabMode.SERVER_MERGE), resp)
        resp
    }

    // =========================================================================
    // OPTION 2: GEMINI REAL-TIME + LIVE GOOGLE SEARCH GROUNDING
    // =========================================================================

    private suspend fun fetchGeminiRealTimeResponse(
        rawInput: String,
        preference: AiModelPreference,
        cacheKey: String,
        bypassCache: Boolean,
        preferredGsmArenaUrl: String?,
        knownHeroSpec: DeviceSpecEntity?,
        onStageChanged: (stageAiName: String, stageSubtitle: String) -> Unit
    ): AiCompatibilityResponse {
        val startMs = System.currentTimeMillis()
        val normalized = SmartQueryEngine.normalizeQueryForAi(rawInput)
        val displayTarget = normalized.coreQuery.ifBlank { normalized.correctedQuery.ifBlank { rawInput } }

        val localOrKnownHero = knownHeroSpec ?: gsmArenaRepository.findBestLocalSpec(displayTarget)
        val savedKey = try {
            themePreferences.getGeminiApiKey()
        } catch (_: Throwable) {
            ""
        }

        if (savedKey.isBlank()) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            return AiCompatibilityResponse(
                query = rawInput,
                normalizedQuery = localOrKnownHero?.model?.ifBlank { displayTarget } ?: displayTarget,
                respondingAiName = AI_NAME_GEMINI_SETUP,
                respondingModelId = "gemini-setup-required",
                matchedModels = emptyList(),
                rawText = "",
                latencyMs = latency,
                stageTag = "SETUP NEEDED",
                specSummary = formatSpecSummary(localOrKnownHero),
                wasTypoCorrected = normalized.wasTypoCorrected,
                isFuzzyFallback = false,
                fromCache = false,
                heroSpec = localOrKnownHero,
                masterModelName = localOrKnownHero?.model ?: displayTarget,
                masterImageUrl = localOrKnownHero?.imageUrl.orEmpty(),
                matchedItems = emptyList(),
                excludedCount = 0,
                activeSources = emptyList(),
                isExactFitOnly = false,
                exactFitHint = null,
                aiTabMode = AiTabMode.GEMINI_REALTIME,
                isGroundedWithGoogleSearch = false,
                requiresGeminiSetup = true
            )
        }

        onStageChanged(
            AI_NAME_GEMINI_FLASH,
            "Searching real-time specs via Gemini 2.5 Flash & Google Search for \"$displayTarget\"..."
        )

        val heroSpec = if (localOrKnownHero != null && localOrKnownHero.hasValidDimensions()) {
            localOrKnownHero
        } else {
            withTimeoutOrNull(2_000L) {
                try {
                    gsmArenaRepository.getDeviceSpec(
                        query = displayTarget,
                        preferredDetailUrl = preferredGsmArenaUrl,
                        forceRefresh = false
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    localOrKnownHero
                }
            } ?: localOrKnownHero
        }

        val effectiveHeroModel = heroSpec?.model?.ifBlank { displayTarget } ?: displayTarget
        val specsText = buildGeminiPromptSpecs(heroSpec)
        val geminiResult = queryGeminiRealtimeCascade(
            apiKey = savedKey,
            searchedModel = effectiveHeroModel,
            specsText = specsText,
            bypassCache = bypassCache,
            onStageChanged = onStageChanged
        )

        val excludedKeys = heroSpec?.excludedModelKeys().orEmpty()
        val candidateModels = geminiResult?.models.orEmpty()
        val validatedModels = if (candidateModels.isNotEmpty()) {
            filterGeminiRealtimeCandidates(
                candidates = candidateModels,
                searchedModel = effectiveHeroModel,
                heroSpec = heroSpec
            )
        } else {
            emptyList()
        }

        val mergedNames = mergeConsensusModels(
            orderedLayers = listOf(validatedModels),
            searchedModel = effectiveHeroModel,
            limit = 20
        )
        val filteredNames = mergedNames.filterNot {
            SmartQueryEngine.normalizeModelKeyForMatch(it) in excludedKeys
        }
        val excludedCount = (mergedNames.size - filteredNames.size).coerceAtLeast(0)
        val specSummary = formatSpecSummary(heroSpec)
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val responderName = geminiResult?.respondingAiName ?: AI_NAME_GEMINI_FLASH
        val responderId = geminiResult?.modelId ?: "gemini-2.5-flash"
        val grounded = geminiResult?.isGroundedWithGoogleSearch == true

        if (filteredNames.isEmpty()) {
            val errorNote = geminiResult?.errorMessage?.takeIf { it.isNotBlank() }
            val exactHint = errorNote ?: buildExactFitOnlyHint(effectiveHeroModel, heroSpec)
            val resp = AiCompatibilityResponse(
                query = rawInput,
                normalizedQuery = effectiveHeroModel,
                respondingAiName = responderName,
                respondingModelId = responderId,
                matchedModels = emptyList(),
                rawText = "",
                latencyMs = latency,
                stageTag = if (errorNote != null) "GEMINI ERROR" else STAGE_EXACT_FIT_ONLY,
                specSummary = specSummary,
                wasTypoCorrected = normalized.wasTypoCorrected,
                isFuzzyFallback = false,
                fromCache = false,
                heroSpec = heroSpec,
                masterModelName = effectiveHeroModel,
                masterImageUrl = heroSpec?.imageUrl.orEmpty(),
                matchedItems = emptyList(),
                excludedCount = excludedCount,
                activeSources = listOfNotNull(
                    if (grounded) "Google Search" else null,
                    "Gemini Real-Time"
                ),
                isExactFitOnly = true,
                exactFitHint = exactHint,
                aiTabMode = AiTabMode.GEMINI_REALTIME,
                isGroundedWithGoogleSearch = grounded,
                requiresGeminiSetup = false
            )
            if (errorNote == null) {
                responseCache.put(cacheKey, resp)
            }
            return resp
        }

        val specByKey = HashMap<String, DeviceSpecEntity>().apply {
            heroSpec?.let { put(it.modelKey, it) }
        }
        val geminiKeySet = filteredNames.map { SmartQueryEngine.normalizeModelKeyForMatch(it) }.toSet()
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
            twinKeySet = emptySet(),
            gsmKeySet = emptySet(),
            cloudAiKeySet = geminiKeySet
        )
        val masterImage = matchedItems.firstOrNull { it.modelKey == masterKey }?.imageUrl
            ?: heroSpec?.imageUrl.orEmpty()

        val resp = AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = effectiveHeroModel,
            respondingAiName = responderName,
            respondingModelId = responderId,
            matchedModels = filteredNames,
            rawText = formatBulletList(filteredNames),
            latencyMs = latency,
            stageTag = if (grounded) "Google Search + Gemini" else "Gemini Real-Time",
            specSummary = specSummary,
            wasTypoCorrected = normalized.wasTypoCorrected,
            isFuzzyFallback = false,
            fromCache = false,
            heroSpec = heroSpec,
            masterModelName = masterCandidate,
            masterImageUrl = masterImage,
            matchedItems = matchedItems,
            excludedCount = excludedCount,
            activeSources = listOfNotNull(
                if (grounded) "Google Search" else null,
                "Gemini"
            ),
            isExactFitOnly = false,
            exactFitHint = null,
            aiTabMode = AiTabMode.GEMINI_REALTIME,
            isGroundedWithGoogleSearch = grounded,
            requiresGeminiSetup = false
        )
        responseCache.put(cacheKey, resp)
        return resp
    }

    private fun buildGeminiPromptSpecs(heroSpec: DeviceSpecEntity?): String {
        if (heroSpec == null) return "Verify live via Google Search"
        val parts = ArrayList<String>(4)
        if (heroSpec.displayInches > 4.0) {
            val formatted = String.format(Locale.US, "%.2f\"", heroSpec.displayInches)
                .replace(".00\"", "\"")
            parts.add(formatted)
        }
        parts.add(if (heroSpec.isCurved) "Curved glass" else "Flat glass")
        if (heroSpec.hasValidDimensions()) {
            parts.add(String.format(Locale.US, "%.1f x %.1f mm", heroSpec.heightMm, heroSpec.widthMm))
        }
        val cutout = heroSpec.formattedCutoutLabel()
        if (cutout.isNotBlank()) parts.add(cutout)
        return parts.joinToString(", ").ifBlank { "Verify live via Google Search" }
    }

    private suspend fun queryGeminiRealtimeCascade(
        apiKey: String,
        searchedModel: String,
        specsText: String,
        bypassCache: Boolean,
        onStageChanged: (stageAiName: String, stageSubtitle: String) -> Unit
    ): CloudAiQueryResult? {
        val modelKey = SmartQueryEngine.normalizeModelKeyForMatch(searchedModel)
        if (modelKey.length < 2) return null
        val cloudKey = "gemini_rt|$modelKey"

        if (!bypassCache) {
            cloudAiCache.get(cloudKey)?.let { return it }
        }

        val prompt = buildString {
            appendLine("Find exact tempered glass matching phone models for: $searchedModel (Screen specs if known: $specsText).")
            appendLine("Verify exact screen diagonal, flat vs curved glass edge, and camera cutout using real-time specs.")
            append("Show only confirmed matching models in a plain bullet list (- Brand Model). No explanations or extra text. Never guess or mix different screen sizes (such as M01 vs M01s or T5 vs T5x). If no other model shares the exact same glass, output only: NONE.")
        }

        var lastErrorMsg: String? = null
        for ((modelId, displayName) in GEMINI_MODEL_CASCADE) {
            currentCoroutineContext().ensureActive()
            onStageChanged(
                displayName,
                "Querying $displayName with live Google Search for \"$searchedModel\"..."
            )

            // Attempt 1: With live Google Search Grounding (`"tools": [{"google_search": {}}]`)
            val groundedCall = postGeminiRealtimeGenerateContent(
                apiKey = apiKey,
                modelId = modelId,
                prompt = prompt,
                useGoogleSearchGrounding = true
            )
            if (groundedCall.text != null) {
                val parsed = parseCloudAiReply(
                    rawReply = groundedCall.text,
                    searchedModel = searchedModel,
                    aiName = displayName,
                    modelId = modelId,
                    isGrounded = groundedCall.isGrounded
                )
                cloudAiCache.put(cloudKey, parsed)
                return parsed
            }

            // Automatic single retry without "tools" if free-tier project/model restricts grounding
            if (groundedCall.shouldRetryWithoutTools) {
                val plainCall = postGeminiRealtimeGenerateContent(
                    apiKey = apiKey,
                    modelId = modelId,
                    prompt = prompt,
                    useGoogleSearchGrounding = false
                )
                if (plainCall.text != null) {
                    val parsed = parseCloudAiReply(
                        rawReply = plainCall.text,
                        searchedModel = searchedModel,
                        aiName = displayName,
                        modelId = modelId,
                        isGrounded = false
                    )
                    cloudAiCache.put(cloudKey, parsed)
                    return parsed
                }
                if (!plainCall.errorMessage.isNullOrBlank()) {
                    lastErrorMsg = plainCall.errorMessage
                }
                if (plainCall.isInvalidKeyError) {
                    return CloudAiQueryResult(
                        models = emptyList(),
                        respondingAiName = displayName,
                        modelId = modelId,
                        confirmedNone = false,
                        errorMessage = lastErrorMsg
                    )
                }
            } else {
                if (!groundedCall.errorMessage.isNullOrBlank()) {
                    lastErrorMsg = groundedCall.errorMessage
                }
                if (groundedCall.isInvalidKeyError) {
                    return CloudAiQueryResult(
                        models = emptyList(),
                        respondingAiName = displayName,
                        modelId = modelId,
                        confirmedNone = false,
                        errorMessage = lastErrorMsg
                    )
                }
            }
        }

        return CloudAiQueryResult(
            models = emptyList(),
            respondingAiName = AI_NAME_GEMINI_FLASH,
            modelId = "gemini-2.5-flash",
            confirmedNone = false,
            errorMessage = lastErrorMsg ?: "Gemini Real-Time temporarily unavailable. Check your key or connection."
        )
    }

    private data class GeminiRawCallResult(
        val text: String? = null,
        val isGrounded: Boolean = false,
        val shouldRetryWithoutTools: Boolean = false,
        val isInvalidKeyError: Boolean = false,
        val errorMessage: String? = null
    )

    private suspend fun postGeminiRealtimeGenerateContent(
        apiKey: String,
        modelId: String,
        prompt: String,
        useGoogleSearchGrounding: Boolean
    ): GeminiRawCallResult = withTimeoutOrNull(GEMINI_TIMEOUT_MS + 500L) {
        try {
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
                        )
                    )
                )
                if (useGoogleSearchGrounding) {
                    put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                }
                put("generationConfig", JSONObject().put("temperature", 0.0))
            }
            val url = String.format(Locale.US, GEMINI_GENERATE_ENDPOINT_TEMPLATE, modelId)
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json")
                .header("x-goog-api-key", apiKey.trim())
                .build()

            cloudAiClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string()?.trim().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = try {
                        JSONObject(body).optJSONObject("error")?.optString("message", "").orEmpty().trim()
                    } catch (_: Throwable) {
                        ""
                    }
                    val invalidKey = errMsg.contains("API key not valid", ignoreCase = true) ||
                        errMsg.contains("API_KEY_INVALID", ignoreCase = true) ||
                        resp.code == 401
                    val toolRestricted = useGoogleSearchGrounding && !invalidKey && (
                        resp.code == 400 || resp.code == 403 ||
                            errMsg.contains("google_search", ignoreCase = true) ||
                            errMsg.contains("tool", ignoreCase = true) ||
                            errMsg.contains("search", ignoreCase = true) ||
                            errMsg.contains("grounding", ignoreCase = true)
                        )
                    return@withTimeoutOrNull GeminiRawCallResult(
                        shouldRetryWithoutTools = toolRestricted,
                        isInvalidKeyError = invalidKey,
                        errorMessage = errMsg.ifBlank { "Gemini HTTP ${resp.code}" }
                    )
                }

                if (body.isBlank()) {
                    return@withTimeoutOrNull GeminiRawCallResult(errorMessage = "Empty Gemini response")
                }

                val json = JSONObject(body)
                val firstCandidate = json.optJSONArray("candidates")?.optJSONObject(0)
                    ?: return@withTimeoutOrNull GeminiRawCallResult(errorMessage = "No Gemini candidates returned")

                val parts = firstCandidate.optJSONObject("content")?.optJSONArray("parts")
                val textBuilder = StringBuilder()
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val t = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                        if (t.isNotBlank()) {
                            if (textBuilder.isNotEmpty()) textBuilder.append('\n')
                            textBuilder.append(t)
                        }
                    }
                }
                val finalText = textBuilder.toString().trim().takeIf { it.isNotBlank() }
                val groundingMeta = firstCandidate.optJSONObject("groundingMetadata")
                val hasGrounding = groundingMeta != null && (
                    groundingMeta.length() > 0 ||
                        (groundingMeta.optJSONArray("webSearchQueries")?.length() ?: 0) > 0 ||
                        (groundingMeta.optJSONArray("groundingChunks")?.length() ?: 0) > 0 ||
                        groundingMeta.has("searchEntryPoint")
                    )

                GeminiRawCallResult(
                    text = finalText,
                    isGrounded = hasGrounding
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(AI_REPO_TAG, "Gemini Real-Time POST skipped ($modelId): ${t.message}")
            GeminiRawCallResult(errorMessage = t.localizedMessage ?: "Connection timeout")
        }
    } ?: GeminiRawCallResult(errorMessage = "Gemini request timed out after 8s")

    private suspend fun filterGeminiRealtimeCandidates(
        candidates: List<String>,
        searchedModel: String,
        heroSpec: DeviceSpecEntity?
    ): List<String> = coroutineScope {
        candidates.take(12).map { candidate ->
            async(Dispatchers.IO) {
                if (SmartQueryEngine.areExactSameModel(searchedModel, candidate)) return@async null
                if (SmartQueryEngine.hasSeriesVariantConflict(searchedModel, candidate)) return@async null
                if (SmartQueryEngine.hasTierOrScreenConflict(searchedModel, candidate) &&
                    !SmartQueryEngine.areVerifiedTwins(searchedModel, candidate)
                ) {
                    return@async null
                }
                if (heroSpec != null) {
                    val localCand = gsmArenaRepository.findBestLocalSpec(candidate)
                    if (localCand != null && !gsmArenaRepository.isModelPhysicallyCompatibleWithHero(
                            hero = heroSpec,
                            candidateModel = candidate,
                            allowSameDisplayFactoryMold = false
                        )
                    ) {
                        return@async null
                    }
                }
                candidate
            }
        }.awaitAll().filterNotNull()
    }

    // =========================================================================
    // OPTIONAL CLOUD AI KEY TIER INSIDE SERVER MERGE FALLBACK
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
                queryGeminiRealtimeCascade(
                    apiKey = apiKey,
                    searchedModel = searchedModel,
                    specsText = "Verify live via Google Search",
                    bypassCache = bypassCache,
                    onStageChanged = onStageChanged
                )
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
        modelId: String,
        isGrounded: Boolean = false
    ): CloudAiQueryResult {
        val withoutThink = rawReply.replace(Regex("""(?is)<think>.*?</think>"""), " ").trim()
        if (withoutThink.isBlank() || NONE_REPLY_REGEX.containsMatchIn(withoutThink)) {
            return CloudAiQueryResult(
                models = emptyList(),
                respondingAiName = aiName,
                modelId = modelId,
                confirmedNone = true,
                isGroundedWithGoogleSearch = isGrounded
            )
        }

        val parsed = ArrayList<String>(12)
        val seen = HashSet<String>()
        for (rawLine in withoutThink.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (NONE_REPLY_REGEX.containsMatchIn(trimmed)) {
                return CloudAiQueryResult(
                    models = emptyList(),
                    respondingAiName = aiName,
                    modelId = modelId,
                    confirmedNone = true,
                    isGroundedWithGoogleSearch = isGrounded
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
                if (parsed.size >= 12) break
            }
        }

        return CloudAiQueryResult(
            models = parsed,
            respondingAiName = aiName,
            modelId = modelId,
            confirmedNone = parsed.isEmpty(),
            isGroundedWithGoogleSearch = isGrounded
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
        cloudAiKeySet: Set<String>,
        meiboMoldKeys: Set<String> = emptySet(),
        neMinuteMoldKeys: Set<String> = emptySet()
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
            val inMeibo = key in meiboMoldKeys
            val inNeMinute = key in neMinuteMoldKeys
            val sourceTag = when {
                inMeibo && inNeMinute -> "Meibo + NE-Minute"
                inMeibo -> "Meibo Mold"
                inNeMinute -> "NE-Minute Mold"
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
    ): CatalogConsensusResult = coroutineScope {
        val fastQueries = buildFastDirectQueries(searchedModel)
        if (fastQueries.isEmpty()) {
            return@coroutineScope CatalogConsensusResult(emptyList(), emptySet(), emptySet())
        }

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
        buildCatalogConsensusResult(
            searchedModel = searchedModel,
            rawInputModel = searchedModel,
            meiboMoldGroups = meiboMoldGroups,
            neMinuteMoldGroups = neMinuteMoldGroups
        )
    }

    private fun buildCatalogConsensusResult(
        searchedModel: String,
        rawInputModel: String,
        meiboMoldGroups: List<List<String>>,
        neMinuteMoldGroups: List<List<String>>
    ): CatalogConsensusResult {
        data class MoldConsensusEntry(val label: String, val score: Int, val sourcesMask: Int, val moldCount: Int)
        val scoreMap = LinkedHashMap<String, MoldConsensusEntry>()

        // Verified Factory Molds that explicitly list the searched model are ACCEPTED WITH ALL
        // SIBLING MODELS INTACT — never rejected by blanket suffix/tier rules!
        fun recordFromVerifiedMold(moldModels: List<String>, baseWeight: Int, sourceBit: Int) {
            for (cleaned in moldModels) {
                val candKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
                if (candKey.length < 2) continue
                if (SmartQueryEngine.areExactSameModel(searchedModel, cleaned)) continue
                if (!rawInputModel.equals(searchedModel, ignoreCase = true) &&
                    SmartQueryEngine.areExactSameModel(rawInputModel, cleaned)
                ) {
                    continue
                }
                val matchesSearchedStripped = SmartQueryEngine.matchesWholeModelOrStrippedForMold(
                    entryText = cleaned,
                    fullModel = searchedModel,
                    aliases = emptyList(),
                    cardMentionsCompatibleBrand = true
                ) || (!rawInputModel.equals(searchedModel, ignoreCase = true) &&
                    SmartQueryEngine.matchesWholeModelOrStrippedForMold(
                        entryText = cleaned,
                        fullModel = rawInputModel,
                        aliases = emptyList(),
                        cardMentionsCompatibleBrand = true
                    ))
                if (matchesSearchedStripped &&
                    !cleaned.contains("AI", ignoreCase = true) &&
                    !cleaned.contains("Camera", ignoreCase = true)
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

        val sorted = scoreMap.entries
            .sortedByDescending { (_, entry) ->
                val dualSourceBonus = if (entry.sourcesMask == 3) 400 else 0
                val multiMoldBonus = (entry.moldCount - 1).coerceAtLeast(0) * 35
                dualSourceBonus + multiMoldBonus + entry.score * 10 +
                    (SmartQueryEngine.fuzzyScore(searchedModel, entry.label) * 15.0).toInt()
            }
            .take(18)

        val meiboKeys = HashSet<String>()
        val neMinuteKeys = HashSet<String>()
        val models = ArrayList<String>(sorted.size)
        for ((key, entry) in sorted) {
            models.add(entry.label)
            if ((entry.sourcesMask and 1) != 0) meiboKeys.add(key)
            if ((entry.sourcesMask and 2) != 0) neMinuteKeys.add(key)
        }
        return CatalogConsensusResult(
            models = models,
            meiboKeys = meiboKeys,
            neMinuteKeys = neMinuteKeys
        )
    }

    private suspend fun fetchDirectMeiboMolds(
        queries: List<String>,
        searchedModel: String,
        verifiedTwins: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        bypassCache: Boolean
    ): List<List<String>> = coroutineScope {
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

        extractMoldsFromMeiboProducts(
            products = productBatches.flatMap { it.take(24) },
            searchedModel = searchedModel,
            verifiedTwins = verifiedTwins,
            targetKeys = targetKeys,
            searchedBrand = searchedBrand
        )
    }

    private fun extractMoldsFromMeiboProducts(
        products: List<ProductItem>,
        searchedModel: String,
        verifiedTwins: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?
    ): List<List<String>> {
        val seenProductIds = HashSet<String>()
        val verifiedMolds = ArrayList<List<String>>()
        for (product in products) {
            val pid = product.id.ifBlank { "${product.title}|${product.imageUrl}" }
            if (!seenProductIds.add(pid)) continue

            // Parse BOTH product.mobiles AND product.title so no sibling model is ever missed
            val rawEntries = ArrayList<String>(product.mobiles.size + 4).apply {
                product.mobiles.forEach { addAll(splitCatalogEntry(it)) }
                addAll(splitCatalogEntry(product.title))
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
                if (verifiedMolds.size >= 12) break
            }
        }
        return verifiedMolds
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

        extractMoldsFromNeMinuteItems(
            items = itemBatches.flatMap { it.take(20) },
            searchedModel = searchedModel,
            verifiedTwins = verifiedTwins,
            targetKeys = targetKeys,
            searchedBrand = searchedBrand
        )
    }

    private fun extractMoldsFromNeMinuteItems(
        items: List<NEMinuteItem>,
        searchedModel: String,
        verifiedTwins: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?
    ): List<List<String>> {
        val seenItemKeys = HashSet<String>()
        val verifiedMolds = ArrayList<List<String>>()
        for (item in items) {
            val ikey = "${item.title}|${item.type}|${item.imageUrl}"
            if (!seenItemKeys.add(ikey)) continue

            val titleParts = splitCatalogEntry(item.title)
            var matchedAnyGroup = false

            if (item.deviceGroups.isNotEmpty()) {
                for (group in item.deviceGroups) {
                    val rawGroup = ArrayList<String>(group.devices.size + titleParts.size).apply {
                        addAll(group.devices.flatMap { splitCatalogEntry(it) })
                        if (item.deviceGroups.size == 1) {
                            addAll(titleParts)
                        }
                    }
                    val cleanedEntries = cleanAndDeduplicateMoldEntries(rawGroup, item.title)
                    if (moldContainsTarget(
                            cleanedMoldEntries = cleanedEntries,
                            rawMoldEntries = rawGroup,
                            cardTitle = item.title,
                            searchedModel = searchedModel,
                            verifiedTwins = verifiedTwins,
                            targetKeys = targetKeys,
                            searchedBrand = searchedBrand
                        )
                    ) {
                        matchedAnyGroup = true
                        verifiedMolds.add(cleanedEntries)
                        if (verifiedMolds.size >= 12) break
                    }
                }
            }

            if (!matchedAnyGroup) {
                val combinedRaw = ArrayList<String>(item.compatibleDevices.size + titleParts.size).apply {
                    item.compatibleDevices.forEach { addAll(splitCatalogEntry(it)) }
                    addAll(titleParts)
                }
                val cleanedEntries = cleanAndDeduplicateMoldEntries(combinedRaw, item.title)
                if (moldContainsTarget(
                        cleanedMoldEntries = cleanedEntries,
                        rawMoldEntries = combinedRaw,
                        cardTitle = item.title,
                        searchedModel = searchedModel,
                        verifiedTwins = verifiedTwins,
                        targetKeys = targetKeys,
                        searchedBrand = searchedBrand
                    )
                ) {
                    verifiedMolds.add(cleanedEntries)
                }
            }

            if (verifiedMolds.size >= 12) break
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
        var text = LEADING_FOR_NOISE_REGEX.replace(raw.trim(), "")
        text = LEADING_SKU_PREFIX_REGEX.replace(text, "")
        val translated = SmartQueryEngine.normalizeCatalogModelLabel(text)
        if (translated.isBlank()) return null
        var noGlassNoise = GLASS_NOISE_REGEX.replace(translated, " ")
        noGlassNoise = LEADING_FOR_NOISE_REGEX.replace(noGlassNoise.trim(), "")
        noGlassNoise = LEADING_SKU_PREFIX_REGEX.replace(noGlassNoise.trim(), "")
        val canonical = SmartQueryEngine.normalizeCanonicalChipLabel(noGlassNoise)
        if (canonical.length < 2 || canonical.length > 44) return null
        if (!canonical.any(Char::isDigit) && !KNOWN_DIGITLESS_MODEL_REGEX.containsMatchIn(canonical)) return null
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
