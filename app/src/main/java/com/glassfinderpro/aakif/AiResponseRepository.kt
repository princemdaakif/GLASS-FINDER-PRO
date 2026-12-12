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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

private const val AI_REPO_TAG = "AiResponseRepository"
private const val CATALOG_SOURCE_TIMEOUT_MS = 3_500L
private const val RETAIL_WEB_TIMEOUT_MS = 3_500L
private const val DISPLAY_SPEC_TIMEOUT_SECONDS = 3L
private const val STRICT_MOLD_MAX_NOISY_GROUP_SIZE = 12
private const val RETAIL_BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

private val SLASH_SPLIT_REGEX = Regex("""(?:\s*[,/|;\r\n、，／]+\s*|\s+\+\s+(?!$)|(?<=\w)\+(?=\s+[A-Za-z0-9]))""")
private val LEADING_SKU_PREFIX_REGEX = Regex("""^(?:w|ag|p|h|ne|m|t|g|s|x)-[a-z0-9\-]+\s*""", RegexOption.IGNORE_CASE)
private val LEADING_FOR_NOISE_REGEX = Regex("""(?i)^(?:for|compatible\s+with|fits)\s+""")
private val GLASS_NOISE_REGEX = Regex(
    """(?i)\b(tempered|glass|screen|protector|guard|full\s*glue|glue|prince|hydrogel|soft|film|nano|anti[- ]?shock|original|premium|uv|5d|6d|9d|11d|21d|hd\s*clear|hd|matte|privacy|anti[- ]?glare|anti[- ]?spy|esd|super\s*d|super|og|borderless|clear|black\s*border|curved\s*glass|ceramic|0\.\d+\s*mm)\b"""
)
private val DISPLAY_INCH_REGEX = Regex("""(?i)\b([5-9]|1[0-5])\.\d{1,2}\s*(?:-?\s*inch(?:es)?|["”″])""")
private val CURVED_HINT_REGEX = Regex("""(?i)\b(curved|3d\s+curved|quad[- ]?curved|waterfall|edge\s+display|dual[- ]?edge)\b""")
private val DYNAMIC_ISLAND_REGEX = Regex("""(?i)\b(dynamic\s+island|pill[- ]?shaped\s+cutout|capsule\s+cutout)\b""")
private val WATERDROP_REGEX = Regex("""(?i)\b(waterdrop|dewdrop|v[- ]?notch|u[- ]?notch|teardrop|infinity[- ]?v|infinity[- ]?u|mini[- ]?drop)\b""")
private val PUNCH_HOLE_REGEX = Regex("""(?i)\b(punch[- ]?hole|hole[- ]?punch|infinity[- ]?o|dotdisplay|o[- ]?display|centered\s+punch|in[- ]?display\s+camera)\b""")
private val MULTI_SPACE_REGEX = Regex("""\s+""")
private val RETAIL_PHONE_MENTION_REGEX = Regex(
    """(?i)\b((?:Nothing\s+Phone|Nothing\s+CMF\s+Phone|CMF\s+Phone|Samsung\s+Galaxy\s+Tab|Galaxy\s+Tab|Samsung\s+Galaxy|Galaxy|Redmi\s+Note|Redmi\s+Pad|Redmi|POCO\s+Pad|POCO|Xiaomi\s+Pad|Xiaomi|OnePlus\s+Nord|OnePlus\s+Pad|OnePlus|Realme\s+Narzo|Realme\s+Pad|Realme|OPPO\s+Reno|OPPO\s+Find|OPPO\s+Pad|OPPO|Vivo\s+Pad|Vivo|iQOO|Motorola\s+Edge|Moto|Tecno\s+Spark|Tecno\s+Camon|Tecno\s+Pova|Tecno|Infinix\s+Hot|Infinix\s+Note|Infinix\s+Smart|Infinix\s+Zero|Infinix|Itel|Honor\s+Pad|Honor|Huawei\s+MatePad|Huawei|Lenovo\s+Tab|iPad\s+Pro|iPad\s+Air|iPad\s+Mini|iPad|iPhone|Google\s+Pixel|Pixel|Lava|Nokia)\s+[A-Za-z0-9][A-Za-z0-9\+\-\.]*(?:\s+(?:Pro\s*Max|Pro\+|Pro\s*Plus|Pro|Ultra|Plus|Lite|Neo|Mini|Max|Air|Prime|Turbo|Play|Smart|Power|Edge|Fusion|FE\+|FE|SE|GT|CE|Go|Tablet|5G|4G|\(202[0-6]\)|[0-9]{1,2}(?:\.[0-9])?|[0-9]{1,3}[A-Za-z]?)){0,3})\b"""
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

enum class AiTabMode(val key: String, val label: String) {
    SERVER_MERGE("server_merge", "Server Merge"),
    GEMINI_REALTIME("gemini_realtime", "Gemini Real-Time");

    companion object {
        fun fromKey(raw: String?): AiTabMode =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: SERVER_MERGE
    }
}

@Immutable
data class GeminiKeyVerifyResult(
    val isSuccess: Boolean,
    val message: String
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
    val aiTabMode: AiTabMode = AiTabMode.SERVER_MERGE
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
 * Stage 0: Brand Typo, Chinese Translation & OCR Cleanup (SmartQueryEngine)
 * Stage 1: Instant Offline 170+ Verified Twin-Model & Flat/Curved Display Groups (assets/model_aliases.json)
 * Stage 2: Fast Parallel Dual-Catalog Strict Mold Synthesizer (Meibo + NE-Minute, 3.5s cap per source)
 * Stage 3: Keyless Public Display-Spec Matcher (3s timeout + Tier Conflict Guard + LruCache)
 * Stage 4: Clean Local Fuzzy Model Matcher + 1-Tap Gemini/ChatGPT Prompt Fallback
 */
class AiResponseRepository(context: Context) {

    companion object {
        const val AI_NAME_THREE_SOURCE_FUSION = "Glass Finder AI • 3-Source Fusion Engine"
        const val AI_NAME_VERIFIED_TWIN = "Glass Finder AI • Verified Twin Engine"
        const val AI_NAME_DUAL_CATALOG = "Glass Finder AI • Dual-Catalog Synthesizer"
        const val AI_NAME_DISPLAY_SPEC = "Glass Finder AI • Display Spec Matcher"
        const val AI_NAME_FUZZY_MATCHER = "Glass Finder AI • Fuzzy Model Matcher"
        const val AI_NAME_EXACT_FIT = "Glass Finder AI • Exact Fit Only"
        const val AI_NAME_GEMINI_REALTIME = "Gemini 2.5 Flash • Google Search"
        const val STAGE_EXACT_FIT_ONLY = "EXACT FIT"

        private const val GEMINI_API_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
        private const val DISPLAY_MATCH_SUFFIX = " (Display Size Match • Verify Cutout)"

        fun buildExactFitOnlyHint(modelName: String, spec: DeviceSpecEntity?): String {
            val clean = modelName.trim().ifBlank { "this device" }
            val specTag = spec?.let { s ->
                val edge = if (s.isCurved) "Curved" else "Flat"
                val sizePart = if (s.displayInches > 4.0) {
                    String.format(Locale.US, "%.2f\"", s.displayInches).replace(".00\"", "\"")
                } else {
                    ""
                }
                listOf(sizePart, edge).filter { it.isNotBlank() }.joinToString(" ")
            }?.takeIf { it.isNotBlank() }
            return if (specTag != null) {
                "Use exact-fit tempered glass for $clean ($specTag). Switch tabs below to check factory molds."
            } else {
                "No multi-model group confirmed for $clean yet — use exact-fit glass or check Meibo / NE-Minute below."
            }
        }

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
                referenceModels = listOf("Honor 200 Lite", "Honor X8B", "Honor 200 Smart", "iPhone 15 Plus", "iPhone 16 Plus")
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
                referenceModels = listOf("Samsung Galaxy S24 Ultra", "Samsung Galaxy S25 Ultra", "Infinix Note 40X")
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
    private val gsmArenaRepository by lazy { GsmArenaRepository.getInstance(appContext) }
    private val responseCache = object : LruCache<String, AiCompatibilityResponse>(64) {}
    private val geminiCache = object : LruCache<String, AiCompatibilityResponse>(48) {}
    private val displaySpecCache = object : LruCache<String, DisplaySpecProfile>(64) {}
    private val retailConsensusCache = object : LruCache<String, List<String>>(64) {}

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
        geminiCache.evictAll()
        displaySpecCache.evictAll()
        retailConsensusCache.evictAll()
    }

    fun clearGeminiCache() {
        geminiCache.evictAll()
    }

    suspend fun verifyGeminiApiKey(apiKey: String): GeminiKeyVerifyResult = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.length < 20 || !trimmed.startsWith("AIza")) {
            return@withContext GeminiKeyVerifyResult(
                isSuccess = false,
                message = "Enter a valid Gemini API key starting with AIza..."
            )
        }
        try {
            val client = NetworkHelper.createShortTimeoutClient(timeoutSeconds = 12L)
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", "Reply OK"))
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().put("maxOutputTokens", 8).put("temperature", 0.0)
                )
            }
            val url = "$GEMINI_API_ENDPOINT?key=${URLEncoder.encode(trimmed, "UTF-8")}"
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    GeminiKeyVerifyResult(
                        isSuccess = true,
                        message = "Connected • Gemini 2.5 Flash Ready"
                    )
                } else {
                    val errBody = resp.body?.string().orEmpty()
                    val apiMsg = try {
                        JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty()
                    } catch (_: Throwable) {
                        ""
                    }
                    val reason = when (resp.code) {
                        400, 401, 403 -> apiMsg.ifBlank { "Invalid or restricted API key (HTTP ${resp.code})" }
                        429 -> "Rate limit / quota exceeded (HTTP 429)"
                        else -> apiMsg.ifBlank { "HTTP ${resp.code} from Gemini API" }
                    }
                    GeminiKeyVerifyResult(isSuccess = false, message = reason)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            GeminiKeyVerifyResult(
                isSuccess = false,
                message = "Network error: ${t.localizedMessage ?: "Check connection"}"
            )
        }
    }

    suspend fun fetchGeminiRealTimeResponse(
        phoneModel: String,
        apiKey: String,
        bypassCache: Boolean = false,
        existingHeroSpec: DeviceSpecEntity? = null
    ): AiCompatibilityResponse = withContext(Dispatchers.IO) {
        val rawInput = phoneModel.trim()
        val trimmedKey = apiKey.trim()
        val normalized = SmartQueryEngine.normalizeQueryForAi(rawInput)
        val displayTarget = existingHeroSpec?.model?.takeIf { it.isNotBlank() }
            ?: normalized.coreQuery.ifBlank { normalized.correctedQuery.ifBlank { rawInput } }
        val gCacheKey = SmartQueryEngine.normalizeModelKeyForMatch(displayTarget)

        if (!bypassCache && gCacheKey.isNotEmpty()) {
            geminiCache.get(gCacheKey)?.let { cached ->
                return@withContext cached.copy(fromCache = true)
            }
        }

        val startMs = System.currentTimeMillis()
        val heroSpec = existingHeroSpec ?: gsmArenaRepository.getDeviceSpec(displayTarget)
        val effectiveModel = heroSpec?.model?.takeIf { it.isNotBlank() } ?: displayTarget

        val prompt = buildString {
            appendLine("You are a tempered glass compatibility expert for mobile repair shops.")
            appendLine("Target phone: $effectiveModel")
            appendLine("Find ALL confirmed phone models that use the EXACT same front tempered glass screen protector size & cutout.")
            appendLine("Rules:")
            appendLine("- Return ONLY a bullet list formatted as `- Brand Model` (one per line).")
            appendLine("- Include regional rebrands, identical-screen siblings, and confirmed universal-fit models.")
            appendLine("- Do NOT include explanations, warnings, or extra commentary.")
        }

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
            put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            put("generationConfig", JSONObject().put("temperature", 0.1).put("maxOutputTokens", 1024))
        }

        val client = NetworkHelper.createShortTimeoutClient(timeoutSeconds = 20L)
        val url = "$GEMINI_API_ENDPOINT?key=${URLEncoder.encode(trimmedKey, "UTF-8")}"
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "application/json")
            .build()

        val rawModelText = client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = try {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                } catch (_: Throwable) {
                    ""
                }
                throw IllegalStateException(errMsg.ifBlank { "Gemini API HTTP ${resp.code}" })
            }
            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates")
            val contentObj = candidates?.optJSONObject(0)?.optJSONObject("content")
            val parts = contentObj?.optJSONArray("parts")
            buildString {
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val txt = parts.optJSONObject(i)?.optString("text").orEmpty()
                        if (txt.isNotBlank()) {
                            if (isNotEmpty()) append('\n')
                            append(txt)
                        }
                    }
                }
            }
        }

        val selfKeys = setOfNotNull(
            SmartQueryEngine.normalizeModelKeyForMatch(rawInput),
            SmartQueryEngine.normalizeModelKeyForMatch(effectiveModel),
            SmartQueryEngine.normalizeModelKeyForMatch(SmartQueryEngine.stripBrand(effectiveModel))
        ).filter { it.isNotEmpty() }.toSet()

        val parsedModels = ArrayList<String>()
        val seenKeys = HashSet<String>()
        rawModelText.lines().forEach { line ->
            val trimmedLine = line.trim()
                .removePrefix("-")
                .removePrefix("*")
                .removePrefix("•")
                .trim()
                .replace(Regex("""^\d+[.)]\s*"""), "")
                .trim()
            if (trimmedLine.length < 2) return@forEach
            splitCatalogEntry(trimmedLine).forEach { part ->
                val cleaned = cleanCatalogModelName(part) ?: return@forEach
                val key = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
                if (key.length >= 2 && key !in selfKeys && seenKeys.add(key)) {
                    parsedModels.add(cleaned)
                }
            }
        }

        val finalModels = parsedModels.take(80)
        val matchedItems = buildFallbackMatchedItems(effectiveModel, finalModels, "Gemini")
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val specSummary = heroSpec?.let { spec ->
            val edge = if (spec.isCurved) "Curved" else "Flat"
            val sizePart = if (spec.displayInches > 4.0) {
                String.format(Locale.US, "%.2f\"", spec.displayInches).replace(".00\"", "\"")
            } else {
                ""
            }
            listOf(sizePart, edge, spec.formattedCutoutLabel()).filter { it.isNotBlank() }.joinToString(" • ")
        }

        val resp = AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = effectiveModel,
            respondingAiName = AI_NAME_GEMINI_REALTIME,
            respondingModelId = "gemini-2.5-flash-search",
            matchedModels = finalModels,
            rawText = formatBulletList(finalModels),
            latencyMs = latency,
            stageTag = "GEMINI REAL-TIME",
            specSummary = specSummary,
            wasTypoCorrected = normalized.wasTypoCorrected,
            isFuzzyFallback = false,
            fromCache = false,
            heroSpec = heroSpec,
            masterModelName = effectiveModel,
            masterImageUrl = heroSpec?.imageUrl.orEmpty(),
            matchedItems = matchedItems,
            activeSources = listOf("Gemini", "Google Search"),
            isExactFitOnly = finalModels.isEmpty(),
            exactFitHint = if (finalModels.isEmpty()) buildExactFitOnlyHint(effectiveModel, heroSpec) else null,
            aiTabMode = AiTabMode.GEMINI_REALTIME
        )
        if (gCacheKey.isNotEmpty() && finalModels.isNotEmpty()) {
            geminiCache.put(gCacheKey, resp)
        }
        resp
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
     * Executes the parallel 4-Layer Keyless AI Consensus Pipeline (zero API keys, zero tokens):
     * - Layer 1 (Highest Priority): Factory Mold Consensus (Meibo + NE-Minute ground truth, dual-catalog ranked)
     * - Layer 2: Strict Physical Dimension & Screen Profile Lock (GSMArena ±0.20mm H × ±0.15mm W, ±0.03", exact Flat/Curved & cutout)
     * - Layer 3: Audited Verified Twin Groups (assets/model_aliases.json, gated by physical lock)
     * - Layer 4: Free Keyless Web Retail Consensus (DuckDuckGo HTML snippets, cached + strictly validated)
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

        // Stage 0: Brand Typo, Chinese Label & Suffix Normalization + Alias & Offline DB Hydration
        val normalized = SmartQueryEngine.normalizeQueryForAi(rawInput)
        val displayTarget = normalized.coreQuery.ifBlank { normalized.correctedQuery.ifBlank { rawInput } }
        SmartQueryEngine.ensureBundledAliasesLoaded(appContext)

        currentCoroutineContext().ensureActive()

        onStageChanged(
            "Glass Finder AI",
            "Checking factory molds, screen specs & retail consensus for \"$displayTarget\"..."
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
            val liveRebrands = buildList {
                heroSpec?.model?.takeIf { it.isNotBlank() }?.let { add(it) }
                addAll(heroSpec?.knownAsList().orEmpty())
            }.distinct()
            val dualCatalogModels = if (initialCatalogModels.isEmpty() && shouldRunLiveSources && liveRebrands.isNotEmpty()) {
                synthesizeFromDualCatalogsStrict(
                    searchedModel = heroSpec?.model?.ifBlank { displayTarget } ?: displayTarget,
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
        val gsmCompatibleSpecs = fusionBundle.gsmCompatibleSpecs

        // Confirmed factory mold models (Meibo + NE-Minute) are ground truth even across universal-notch variants;
        // apply physical dimension lock to unverified twin/web candidates only.
        val validatedCatalogModels = fusionBundle.dualCatalogModels
        val validatedTwins = filterModelsByPhysicalLock(
            models = rawStage1Twins,
            heroSpec = heroSpec,
            allowSameDisplayFactoryMold = true
        )
        val validatedRetailModels = filterModelsByPhysicalLock(
            models = fusionBundle.webRetailModels,
            heroSpec = heroSpec,
            allowSameDisplayFactoryMold = true
        )
        val gsmModelNames = gsmCompatibleSpecs.map { it.model }

        val activeSources = ArrayList<String>(4).apply {
            if (validatedCatalogModels.isNotEmpty()) add("Mold")
            if (heroSpec != null || gsmCompatibleSpecs.isNotEmpty()) add("Spec")
            if (validatedTwins.isNotEmpty()) add("Twin")
            if (validatedRetailModels.isNotEmpty()) add("Web")
        }

        val excludedKeys = heroSpec?.excludedModelKeys().orEmpty()
        val hasDirectMatches = validatedCatalogModels.isNotEmpty() ||
            gsmModelNames.isNotEmpty() ||
            validatedTwins.isNotEmpty() ||
            validatedRetailModels.isNotEmpty()

        if (hasDirectMatches || heroSpec != null) {
            val allMergedNames = mergeConsensusModels(
                orderedLayers = listOf(
                    validatedCatalogModels,
                    gsmModelNames,
                    validatedTwins,
                    validatedRetailModels
                ),
                searchedModel = heroSpec?.model ?: displayTarget,
                extraSelfModels = listOfNotNull(displayTarget, heroSpec?.model),
                limit = 120
            )
            val filteredNames = allMergedNames.filterNot {
                SmartQueryEngine.normalizeModelKeyForMatch(it) in excludedKeys
            }
            val excludedCount = (allMergedNames.size - filteredNames.size).coerceAtLeast(0)

            val specByKey = HashMap<String, DeviceSpecEntity>().apply {
                heroSpec?.let { put(it.modelKey, it) }
                gsmCompatibleSpecs.forEach { put(it.modelKey, it) }
            }
            val twinKeySet = validatedTwins.map { SmartQueryEngine.normalizeModelKeyForMatch(it) }.toSet()
            val gsmKeySet = gsmCompatibleSpecs.map { it.modelKey }.toSet()

            val effectiveHeroModel = heroSpec?.model?.ifBlank { displayTarget } ?: displayTarget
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
                gsmKeySet = gsmKeySet
            )

            val masterImage = matchedItems.firstOrNull { it.modelKey == masterKey }?.imageUrl
                ?: heroSpec?.imageUrl.orEmpty()

            val specSummary = heroSpec?.let { spec ->
                val edge = if (spec.isCurved) "Curved" else "Flat"
                val sizePart = if (spec.displayInches > 4.0) {
                    String.format(Locale.US, "%.2f\"", spec.displayInches).replace(".00\"", "\"")
                } else ""
                listOf(sizePart, edge, spec.formattedCutoutLabel()).filter { it.isNotBlank() }.joinToString(" • ")
            }

            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val engineSubtitle = when {
                validatedCatalogModels.isNotEmpty() && heroSpec != null -> "Mold + Spec Consensus"
                validatedCatalogModels.isNotEmpty() && validatedRetailModels.isNotEmpty() -> "Mold + Web Consensus"
                validatedCatalogModels.isNotEmpty() -> "Factory Mold Consensus"
                heroSpec != null && validatedRetailModels.isNotEmpty() -> "Spec + Web Consensus"
                heroSpec != null -> "Verified Spec Lock"
                else -> "Verified Twin Match"
            }
            val stageTag = activeSources.joinToString(" + ").ifBlank { "VERIFIED" }

            val resp = AiCompatibilityResponse(
                query = rawInput,
                normalizedQuery = effectiveHeroModel,
                respondingAiName = engineSubtitle,
                respondingModelId = "consensus-engine-v5",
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
                activeSources = activeSources
            )
            responseCache.put(key, resp)
            return@withContext resp
        }

        currentCoroutineContext().ensureActive()

        // Stage 3: Keyless Public Display-Spec Matcher (3s timeout + Tier Conflict Guard)
        onStageChanged(
            AI_NAME_DISPLAY_SPEC,
            "Checking display size & flat/curved profile for \"$displayTarget\"..."
        )
        val specProfile = lookupPublicDisplaySpec(displayTarget)
        if (specProfile != null) {
            val displayMatches = matchDisplaySpecToGlassFamilies(specProfile, displayTarget)
            if (displayMatches.isNotEmpty()) {
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val cleanItems = buildFallbackMatchedItems(displayTarget, displayMatches, "Display Spec")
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
                    fromCache = false,
                    masterModelName = displayTarget,
                    matchedItems = cleanItems,
                    activeSources = listOf("Display Spec")
                )
                responseCache.put(key, resp)
                return@withContext resp
            }
        }

        currentCoroutineContext().ensureActive()

        // Stage 4: Clean Local Fuzzy Model Matcher (with Chinese cleanup & Tier Conflict Guard)
        onStageChanged(
            AI_NAME_FUZZY_MATCHER,
            "Finding closest compatible models for \"$displayTarget\"..."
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
        val fuzzyItems = buildFallbackMatchedItems(displayTarget, fuzzyModels, "Similar")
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
            fromCache = false,
            masterModelName = displayTarget,
            matchedItems = fuzzyItems,
            activeSources = listOf("Local Fuzzy")
        )
        if (fuzzyModels.isNotEmpty()) {
            responseCache.put(key, resp)
        }
        resp
    }

    private fun selectMasterModel(
        searchedModel: String,
        heroSpec: DeviceSpecEntity?,
        siblings: List<String>,
        specByKey: Map<String, DeviceSpecEntity>
    ): String {
        if (siblings.isEmpty()) return searchedModel
        val knownAsFirst = heroSpec?.knownAsList()?.firstOrNull { alias ->
            val ak = SmartQueryEngine.normalizeModelKeyForMatch(alias)
            siblings.any { SmartQueryEngine.normalizeModelKeyForMatch(it) == ak }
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
        gsmKeySet: Set<String>
    ): List<MatchedPhoneItem> {
        val items = ArrayList<MatchedPhoneItem>(siblingModels.size + 1)
        val seenKeys = HashSet<String>()

        // 1. Pinned searched model card first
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

        // 2. All verified compatible siblings with Room thumbnails attached
        for (modelName in siblingModels) {
            val cleanName = modelName.replace(Regex("""\s*\(Display Size Match[^)]*\)$""", RegexOption.IGNORE_CASE), "").trim()
            val key = SmartQueryEngine.normalizeModelKeyForMatch(cleanName)
            if (key.length < 2 || !seenKeys.add(key)) continue
            val spec = specByKey[key] ?: gsmArenaRepository.findBestLocalSpec(cleanName, key)
            val sourceTag = when {
                key in twinKeySet && key in gsmKeySet -> "Verified + GSMArena"
                key in gsmKeySet -> "GSMArena Match"
                key in twinKeySet -> "Verified Twin"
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

    private suspend fun buildFallbackMatchedItems(
        searchedModel: String,
        models: List<String>,
        sourceTag: String
    ): List<MatchedPhoneItem> {
        val items = ArrayList<MatchedPhoneItem>(models.size + 1)
        val seen = HashSet<String>()
        val searchedKey = SmartQueryEngine.normalizeModelKeyForMatch(searchedModel)
        if (searchedKey.isNotEmpty() && seen.add(searchedKey)) {
            val local = gsmArenaRepository.findBestLocalSpec(searchedModel, searchedKey)
            items.add(
                MatchedPhoneItem(
                    modelKey = searchedKey,
                    model = searchedModel,
                    brand = local?.brand ?: GsmArenaRepository.extractBrandFromModel(searchedModel),
                    imageUrl = local?.imageUrl.orEmpty(),
                    displayInches = local?.displayInches ?: 0.0,
                    sourceTag = "Searched",
                    isSearched = true,
                    isMaster = true
                )
            )
        }
        for (raw in models) {
            val clean = raw.replace(Regex("""\s*\(Display Size Match[^)]*\)$""", RegexOption.IGNORE_CASE), "").trim()
            val key = SmartQueryEngine.normalizeModelKeyForMatch(clean)
            if (key.length < 2 || !seen.add(key)) continue
            val local = gsmArenaRepository.findBestLocalSpec(clean, key)
            items.add(
                MatchedPhoneItem(
                    modelKey = key,
                    model = local?.model?.ifBlank { clean } ?: clean,
                    brand = local?.brand ?: GsmArenaRepository.extractBrandFromModel(clean),
                    imageUrl = local?.imageUrl.orEmpty(),
                    displayInches = local?.displayInches ?: 0.0,
                    sourceTag = sourceTag,
                    isSearched = false,
                    isMaster = false
                )
            )
        }
        return items
    }

    private fun lookupVerifiedTwins(rawInput: String, normalized: NormalizedQueryResult): List<String> {
        val rawHits = SmartQueryEngine.getAliasGroupModels(normalized.coreQuery, limit = 16)
            .ifEmpty { SmartQueryEngine.getAliasGroupModels(normalized.correctedQuery, limit = 16) }
            .ifEmpty { SmartQueryEngine.getAliasGroupModels(rawInput, limit = 16) }
        return rawHits.mapNotNull { cleanCatalogModelName(it) }.distinctBy { SmartQueryEngine.normalizeModelKeyForMatch(it) }
    }

    /**
     * Builds up to 2 fast, non-destructive search queries for direct mold lookup.
     * NEVER drops tier words (Lite/Pro/Ultra) and NEVER searches broad single-brand tokens ("HONOR").
     */
    private fun buildFastDirectQueries(searchedModel: String): List<String> {
        val queries = LinkedHashSet<String>()
        val core = SmartQueryEngine.normalizeCatalogModelLabel(searchedModel).ifBlank { searchedModel.trim() }
        if (core.length >= 2) queries.add(core)

        // At most 1 spacing/compact variant (e.g., "Honor 200 Lite" -> "Honor 200Lite") if different
        SmartQueryEngine.generateSpacingVariants(core).firstOrNull()?.let { variant ->
            if (variant.length >= 3) queries.add(variant)
        }

        // Check stripped core + spacing variant as secondary lookups (up to 3 total)
        val noBrand = SmartQueryEngine.stripBrand(core)
        if (!noBrand.equals(core, ignoreCase = true) && noBrand.length >= 2) {
            queries.add(noBrand)
        }
        SmartQueryEngine.generateSpacingVariants(core).firstOrNull()?.let { variant ->
            if (variant.length >= 2) queries.add(variant)
        }
        return queries.take(3)
    }

    /**
     * Extracts all starred (matched) models from loaded Meibo and NE-Minute catalog cards
     * using exact boundary + brand-stripped matching (e.g., `"Y04"` -> `"VIVO Y04"` without
     * picking `"VIVO Y04S"` or `"VIVO Y104"`).
     */
    fun extractStarredCatalogModels(
        query: String,
        meiboProducts: List<ProductItem>,
        neMinuteItems: List<NEMinuteItem>
    ): List<String> {
        val norm = SmartQueryEngine.normalizeQueryForAi(query)
        val displayTarget = norm.coreQuery.ifBlank { query.trim() }
        val targetKeys = buildStrictTargetKeys(displayTarget, emptyList())
        val searchedBrand = extractLeadingBrandToken(displayTarget)
        val searchedNoBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(
            SmartQueryEngine.stripBrand(displayTarget)
        )
        if (targetKeys.isEmpty() && searchedNoBrandKey.isEmpty()) return emptyList()

        val found = LinkedHashMap<String, String>()

        fun scanRawEntry(raw: String) {
            for (part in splitCatalogEntry(raw)) {
                val cleaned = cleanCatalogModelName(part) ?: continue
                if (SmartQueryEngine.matchesExactModelOrBrandStripped(
                        candidate = cleaned,
                        targetKeys = targetKeys,
                        searchedNoBrandKey = searchedNoBrandKey,
                        searchedBrand = searchedBrand,
                        resolvedBrand = null
                    )
                ) {
                    val k = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
                    if (k.isNotEmpty()) {
                        val existing = found[k]
                        found[k] = if (existing == null) cleaned else chooseCleanerLabel(existing, cleaned)
                    }
                }
            }
        }

        meiboProducts.forEach { product ->
            product.mobiles.forEach(::scanRawEntry)
            val cleanedTitle = LEADING_SKU_PREFIX_REGEX.replace(product.title, "").trim()
            scanRawEntry(cleanedTitle)
        }
        neMinuteItems.forEach { item ->
            if (item.deviceGroups.isNotEmpty()) {
                item.deviceGroups.forEach { g -> g.devices.forEach(::scanRawEntry) }
            } else {
                item.compatibleDevices.forEach(::scanRawEntry)
            }
            val cleanedTitle = LEADING_SKU_PREFIX_REGEX.replace(item.title, "").trim()
            scanRawEntry(cleanedTitle)
        }

        return found.values
            .sortedWith(
                compareByDescending<String> { extractLeadingBrandToken(it) != null }
                    .thenBy { it.length }
            )
    }

    /**
     * Re-synthesizes the full Glass Finder AI compatibility result directly from already-loaded
     * live Meibo and NE-Minute catalog lists (plus GSMArena spec & verified twins) so that once
     * catalogs finish loading, ALL unique compatible models from matched molds appear immediately.
     */
    suspend fun synthesizeFromCatalogs(
        phoneModel: String,
        preference: AiModelPreference,
        meiboProducts: List<ProductItem>,
        neMinuteItems: List<NEMinuteItem>,
        existingHeroSpec: DeviceSpecEntity? = null
    ): AiCompatibilityResponse = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val rawInput = phoneModel.trim()
        val normalized = SmartQueryEngine.normalizeQueryForAi(rawInput)
        val displayTarget = normalized.coreQuery.ifBlank { normalized.correctedQuery.ifBlank { rawInput } }
        SmartQueryEngine.ensureBundledAliasesLoaded(appContext)

        val starredModels = extractStarredCatalogModels(displayTarget, meiboProducts, neMinuteItems)
        val rawStage1Twins = lookupVerifiedTwins(rawInput, normalized)
        val liveRebrands = existingHeroSpec?.knownAsList().orEmpty()
        val targetSeedModels = (rawStage1Twins + liveRebrands + starredModels +
            listOfNotNull(existingHeroSpec?.model)).distinct()

        val targetKeys = buildStrictTargetKeys(displayTarget, targetSeedModels)
        val searchedBrand = extractLeadingBrandToken(displayTarget)
        val resolvedBrand = searchedBrand
            ?: existingHeroSpec?.brand?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: starredModels.firstNotNullOfOrNull { extractLeadingBrandToken(it) }
        val searchedNoBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(
            SmartQueryEngine.stripBrand(displayTarget)
        )

        val meiboMoldGroups = extractMatchingMeiboMolds(
            products = meiboProducts,
            targetKeys = targetKeys,
            searchedBrand = searchedBrand,
            resolvedBrand = resolvedBrand,
            searchedNoBrandKey = searchedNoBrandKey,
            maxMolds = 16
        )
        val neMinuteMoldGroups = extractMatchingNeMinuteMolds(
            items = neMinuteItems,
            targetKeys = targetKeys,
            searchedBrand = searchedBrand,
            resolvedBrand = resolvedBrand,
            searchedNoBrandKey = searchedNoBrandKey,
            maxMolds = 16
        )

        val selfModels = (listOfNotNull(displayTarget, existingHeroSpec?.model) + starredModels).distinct()
        val synthesizedCatalogModels = scoreAndMergeMoldGroups(
            searchedModel = displayTarget,
            selfModels = selfModels,
            searchedBrand = searchedBrand,
            resolvedBrand = resolvedBrand,
            meiboMoldGroups = meiboMoldGroups,
            neMinuteMoldGroups = neMinuteMoldGroups,
            limit = 120
        )

        val gsmCompatibleSpecs = if (existingHeroSpec != null) {
            gsmArenaRepository.findCompatibleSpecs(existingHeroSpec)
        } else {
            emptyList()
        }
        val validatedTwins = filterModelsByPhysicalLock(
            models = rawStage1Twins,
            heroSpec = existingHeroSpec,
            allowSameDisplayFactoryMold = true
        )
        val cachedWebModels = retailConsensusCache.get(
            SmartQueryEngine.normalizeModelKeyForMatch(displayTarget)
        ).orEmpty()
        val gsmModelNames = gsmCompatibleSpecs.map { it.model }

        val effectiveHeroModel = existingHeroSpec?.model?.ifBlank { null }
            ?: starredModels.firstOrNull { extractLeadingBrandToken(it) != null }
            ?: displayTarget

        val allMergedNames = mergeConsensusModels(
            orderedLayers = listOf(
                synthesizedCatalogModels,
                gsmModelNames,
                validatedTwins,
                cachedWebModels
            ),
            searchedModel = effectiveHeroModel,
            extraSelfModels = selfModels,
            limit = 120
        )
        val excludedKeys = existingHeroSpec?.excludedModelKeys().orEmpty()
        val filteredNames = allMergedNames.filterNot {
            SmartQueryEngine.normalizeModelKeyForMatch(it) in excludedKeys
        }
        val excludedCount = (allMergedNames.size - filteredNames.size).coerceAtLeast(0)

        val activeSources = ArrayList<String>(4).apply {
            if (synthesizedCatalogModels.isNotEmpty()) add("Mold")
            if (existingHeroSpec != null || gsmCompatibleSpecs.isNotEmpty()) add("Spec")
            if (validatedTwins.isNotEmpty()) add("Twin")
            if (cachedWebModels.isNotEmpty()) add("Web")
        }

        val specByKey = HashMap<String, DeviceSpecEntity>().apply {
            existingHeroSpec?.let { put(it.modelKey, it) }
            gsmCompatibleSpecs.forEach { put(it.modelKey, it) }
        }
        val twinKeySet = validatedTwins.map { SmartQueryEngine.normalizeModelKeyForMatch(it) }.toSet()
        val gsmKeySet = gsmCompatibleSpecs.map { it.modelKey }.toSet()

        val effectiveHeroKey = SmartQueryEngine.normalizeModelKeyForMatch(effectiveHeroModel)
        val masterCandidate = selectMasterModel(
            searchedModel = effectiveHeroModel,
            heroSpec = existingHeroSpec,
            siblings = filteredNames,
            specByKey = specByKey
        )
        val masterKey = SmartQueryEngine.normalizeModelKeyForMatch(masterCandidate)

        val matchedItems = buildMatchedPhoneItems(
            searchedModel = effectiveHeroModel,
            searchedKey = effectiveHeroKey,
            heroSpec = existingHeroSpec,
            masterKey = masterKey,
            siblingModels = filteredNames,
            specByKey = specByKey,
            twinKeySet = twinKeySet,
            gsmKeySet = gsmKeySet
        )

        val masterImage = matchedItems.firstOrNull { it.modelKey == masterKey }?.imageUrl
            ?: existingHeroSpec?.imageUrl.orEmpty()

        val specSummary = existingHeroSpec?.let { spec ->
            val edge = if (spec.isCurved) "Curved" else "Flat"
            val sizePart = if (spec.displayInches > 4.0) {
                String.format(Locale.US, "%.2f\"", spec.displayInches).replace(".00\"", "\"")
            } else ""
            listOf(sizePart, edge, spec.formattedCutoutLabel()).filter { it.isNotBlank() }.joinToString(" • ")
        }

        val hasMoldMatches = synthesizedCatalogModels.isNotEmpty()
        val engineSubtitle = when {
            hasMoldMatches && existingHeroSpec != null -> "Mold + Spec Consensus"
            hasMoldMatches -> "Factory Mold Consensus"
            existingHeroSpec != null && filteredNames.isNotEmpty() -> "Verified Spec Lock"
            filteredNames.isNotEmpty() -> "Verified Twin Match"
            else -> AI_NAME_FUZZY_MATCHER
        }
        val stageTag = if (activeSources.isNotEmpty()) {
            activeSources.joinToString(" + ")
        } else {
            "STAGE 2 • CATALOG SYNTHESIS"
        }

        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val resp = AiCompatibilityResponse(
            query = rawInput,
            normalizedQuery = effectiveHeroModel,
            respondingAiName = engineSubtitle,
            respondingModelId = "catalog-mold-synthesizer-v6",
            matchedModels = filteredNames,
            rawText = formatBulletList(filteredNames),
            latencyMs = latency,
            stageTag = stageTag,
            specSummary = specSummary,
            wasTypoCorrected = normalized.wasTypoCorrected,
            isFuzzyFallback = filteredNames.isEmpty(),
            fromCache = false,
            heroSpec = existingHeroSpec,
            masterModelName = masterCandidate,
            masterImageUrl = masterImage,
            matchedItems = matchedItems,
            excludedCount = excludedCount,
            activeSources = activeSources
        )
        if (filteredNames.isNotEmpty()) {
            responseCache.put(cacheKey(rawInput, preference), resp)
        }
        resp
    }

    /**
     * Stage 2: Runs fast direct Meibo and NE-Minute lookups concurrently (3.5s cap each)
     * and applies STRICT mold-match filtering:
     * - A product card / NE-Minute device group contributes ALL its sibling models when that card/group
     *   matches the searched model via full key, brand-stripped key, or verified/resolved twin key.
     * - Raw Chinese labels & OCR typos are cleaned to English and deduplicated case-insensitively.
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
        val resolvedBrand = searchedBrand
            ?: verifiedTwins.firstNotNullOfOrNull { extractLeadingBrandToken(it) }
        val searchedNoBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(
            SmartQueryEngine.stripBrand(searchedModel)
        )

        val meiboDeferred = async {
            withTimeoutOrNull(CATALOG_SOURCE_TIMEOUT_MS) {
                fetchDirectMeiboMolds(
                    queries = fastQueries,
                    targetKeys = targetKeys,
                    searchedBrand = searchedBrand,
                    resolvedBrand = resolvedBrand,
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
                    resolvedBrand = resolvedBrand,
                    searchedNoBrandKey = searchedNoBrandKey,
                    bypassCache = bypassCache
                )
            }.orEmpty()
        }

        val meiboMoldGroups = meiboDeferred.await()
        val neMinuteMoldGroups = neMinuteDeferred.await()

        scoreAndMergeMoldGroups(
            searchedModel = searchedModel,
            selfModels = listOf(searchedModel) + verifiedTwins.filter {
                val noBrand = SmartQueryEngine.normalizeModelKeyForMatch(SmartQueryEngine.stripBrand(it))
                searchedNoBrandKey.isNotEmpty() && noBrand == searchedNoBrandKey
            },
            searchedBrand = searchedBrand,
            resolvedBrand = resolvedBrand,
            meiboMoldGroups = meiboMoldGroups,
            neMinuteMoldGroups = neMinuteMoldGroups,
            limit = 120
        )
    }

    private fun scoreAndMergeMoldGroups(
        searchedModel: String,
        selfModels: List<String>,
        searchedBrand: String?,
        resolvedBrand: String?,
        meiboMoldGroups: List<List<String>>,
        neMinuteMoldGroups: List<List<String>>,
        limit: Int
    ): List<String> {
        val selfKeys = selfModels
            .map { SmartQueryEngine.normalizeModelKeyForMatch(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        val searchedNoBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(
            SmartQueryEngine.stripBrand(searchedModel)
        )

        // Track label, accumulated consensus weight, and source bitmask (1 = Meibo, 2 = NE-Minute)
        data class MoldConsensusEntry(val label: String, val score: Int, val sourcesMask: Int, val moldCount: Int)
        val scoreMap = LinkedHashMap<String, MoldConsensusEntry>()

        fun isSearchedSelf(candidate: String, candKey: String): Boolean {
            if (candKey in selfKeys) return true
            val candNoBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(SmartQueryEngine.stripBrand(candidate))
            if (searchedNoBrandKey.length >= 2 && candNoBrandKey == searchedNoBrandKey) {
                val candBrand = extractLeadingBrandToken(candidate)
                val effectiveBrand = searchedBrand ?: resolvedBrand
                if (effectiveBrand == null || candBrand == null || candBrand == effectiveBrand) {
                    return true
                }
            }
            return false
        }

        fun recordFromVerifiedMold(moldModels: List<String>, baseWeight: Int, sourceBit: Int) {
            for (cleaned in moldModels) {
                val candKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
                if (candKey.length < 2 || isSearchedSelf(cleaned, candKey)) continue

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

        // Dual-catalog confirmed models (Meibo AND NE-Minute = sourcesMask == 3) get top consensus boost
        return scoreMap.values
            .sortedByDescending { entry ->
                val dualSourceBonus = if (entry.sourcesMask == 3) 400 else 0
                val multiMoldBonus = (entry.moldCount - 1).coerceAtLeast(0) * 35
                dualSourceBonus + multiMoldBonus + entry.score * 10 +
                    (SmartQueryEngine.fuzzyScore(searchedModel, entry.label) * 15.0).toInt()
            }
            .map { it.label }
            .take(limit)
    }

    private suspend fun fetchDirectMeiboMolds(
        queries: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        resolvedBrand: String?,
        searchedNoBrandKey: String,
        bypassCache: Boolean
    ): List<List<String>> {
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

            val verifiedMolds = extractMatchingMeiboMolds(
                products = products,
                targetKeys = targetKeys,
                searchedBrand = searchedBrand,
                resolvedBrand = resolvedBrand,
                searchedNoBrandKey = searchedNoBrandKey,
                maxMolds = 16
            )
            // Early exit as soon as direct mold matches are found — skip further retries!
            if (verifiedMolds.isNotEmpty()) return verifiedMolds
        }
        return emptyList()
    }

    private fun extractMatchingMeiboMolds(
        products: List<ProductItem>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        resolvedBrand: String?,
        searchedNoBrandKey: String,
        maxMolds: Int = 16
    ): List<List<String>> {
        val verifiedMolds = ArrayList<List<String>>()
        for (product in products.take(40)) {
            val cleanedTitle = LEADING_SKU_PREFIX_REGEX.replace(product.title, "").trim()
            val rawEntries = ArrayList<String>(product.mobiles.size + 4)
            product.mobiles.forEach { rawEntries.addAll(splitCatalogEntry(it)) }
            rawEntries.addAll(splitCatalogEntry(cleanedTitle))

            val cleanedEntries = cleanAndDeduplicateMoldEntries(rawEntries, product.title)
            if (moldContainsTarget(
                    cleanedMoldEntries = cleanedEntries,
                    rawEntries = rawEntries,
                    cardTitle = cleanedTitle,
                    targetKeys = targetKeys,
                    searchedBrand = searchedBrand,
                    resolvedBrand = resolvedBrand,
                    searchedNoBrandKey = searchedNoBrandKey
                )
            ) {
                verifiedMolds.add(cleanedEntries)
                if (verifiedMolds.size >= maxMolds) break
            }
        }
        return verifiedMolds
    }

    private suspend fun fetchDirectNeMinuteMolds(
        queries: List<String>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        resolvedBrand: String?,
        searchedNoBrandKey: String,
        bypassCache: Boolean
    ): List<List<String>> {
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

            val verifiedMolds = extractMatchingNeMinuteMolds(
                items = items,
                targetKeys = targetKeys,
                searchedBrand = searchedBrand,
                resolvedBrand = resolvedBrand,
                searchedNoBrandKey = searchedNoBrandKey,
                maxMolds = 16
            )
            // Early exit as soon as direct mold matches are found — skip further retries!
            if (verifiedMolds.isNotEmpty()) return verifiedMolds
        }
        return emptyList()
    }

    private fun extractMatchingNeMinuteMolds(
        items: List<NEMinuteItem>,
        targetKeys: Set<String>,
        searchedBrand: String?,
        resolvedBrand: String?,
        searchedNoBrandKey: String,
        maxMolds: Int = 16
    ): List<List<String>> {
        val verifiedMolds = ArrayList<List<String>>()
        for (item in items.take(40)) {
            val cleanedTitle = LEADING_SKU_PREFIX_REGEX.replace(item.title, "").trim()
            val candidateGroups = if (item.deviceGroups.isNotEmpty()) {
                item.deviceGroups.map { it.devices }
            } else {
                listOf(item.compatibleDevices)
            }
            for (rawGroup in candidateGroups) {
                val splitParts = ArrayList<String>(rawGroup.size + 4)
                rawGroup.forEach { splitParts.addAll(splitCatalogEntry(it)) }
                splitParts.addAll(splitCatalogEntry(cleanedTitle))

                val cleanedEntries = cleanAndDeduplicateMoldEntries(splitParts, item.title)
                if (moldContainsTarget(
                        cleanedMoldEntries = cleanedEntries,
                        rawEntries = splitParts,
                        cardTitle = cleanedTitle,
                        targetKeys = targetKeys,
                        searchedBrand = searchedBrand,
                        resolvedBrand = resolvedBrand,
                        searchedNoBrandKey = searchedNoBrandKey
                    )
                ) {
                    verifiedMolds.add(cleanedEntries)
                    if (verifiedMolds.size >= maxMolds) break
                }
            }
            if (verifiedMolds.size >= maxMolds) break
        }
        return verifiedMolds
    }

    private fun buildStrictTargetKeys(searchedModel: String, verifiedTwins: List<String>): Set<String> {
        val keys = LinkedHashSet<String>()
        val primaryKey = SmartQueryEngine.normalizeModelKeyForMatch(searchedModel)
        if (primaryKey.isNotEmpty()) keys.add(primaryKey)

        val strippedKey = SmartQueryEngine.normalizeModelKeyForMatch(
            SmartQueryEngine.stripBrand(searchedModel)
        )
        if (strippedKey.length >= 2) keys.add(strippedKey)

        // Include Samsung Galaxy <-> Galaxy and Motorola <-> Moto equivalence
        val lower = SmartQueryEngine.normalizeCatalogModelLabel(searchedModel).lowercase(Locale.ROOT)
        if (lower.startsWith("samsung galaxy ")) {
            keys.add(SmartQueryEngine.normalizeModelKeyForMatch(lower.removePrefix("samsung ")))
        } else if (lower.startsWith("galaxy ")) {
            keys.add(SmartQueryEngine.normalizeModelKeyForMatch("samsung $lower"))
        } else if (lower.startsWith("motorola ")) {
            keys.add(SmartQueryEngine.normalizeModelKeyForMatch("moto " + lower.removePrefix("motorola ")))
        }

        verifiedTwins.forEach { twin ->
            val tk = SmartQueryEngine.normalizeModelKeyForMatch(twin)
            if (tk.isNotEmpty()) keys.add(tk)
            val strippedTwin = SmartQueryEngine.normalizeModelKeyForMatch(SmartQueryEngine.stripBrand(twin))
            if (strippedTwin.length >= 2) keys.add(strippedTwin)
        }
        return keys
    }

    /**
     * Strict Mold Membership Check:
     * Matches if at least one normalized model inside the card matches by EITHER its full normalized key
     * OR its brand-stripped canonical key against targetKeys (query, stripBrand(query), alias/brand-expanded,
     * and starred models), enforcing exact suffix/number boundaries (`Y04` != `Y04S` != `Y104`).
     */
    private fun moldContainsTarget(
        cleanedMoldEntries: List<String>,
        rawEntries: List<String>,
        cardTitle: String,
        targetKeys: Set<String>,
        searchedBrand: String?,
        resolvedBrand: String?,
        searchedNoBrandKey: String
    ): Boolean {
        if (targetKeys.isEmpty()) return false

        for (entry in cleanedMoldEntries) {
            if (SmartQueryEngine.matchesExactModelOrBrandStripped(
                    candidate = entry,
                    targetKeys = targetKeys,
                    searchedNoBrandKey = searchedNoBrandKey,
                    searchedBrand = searchedBrand,
                    resolvedBrand = resolvedBrand
                )
            ) {
                return true
            }
        }

        for (raw in rawEntries) {
            if (SmartQueryEngine.matchesExactModelOrBrandStripped(
                    candidate = raw,
                    targetKeys = targetKeys,
                    searchedNoBrandKey = searchedNoBrandKey,
                    searchedBrand = searchedBrand,
                    resolvedBrand = resolvedBrand
                )
            ) {
                return true
            }
        }

        if (cardTitle.isNotBlank()) {
            for (part in splitCatalogEntry(cardTitle)) {
                if (SmartQueryEngine.matchesExactModelOrBrandStripped(
                        candidate = part,
                        targetKeys = targetKeys,
                        searchedNoBrandKey = searchedNoBrandKey,
                        searchedBrand = searchedBrand,
                        resolvedBrand = resolvedBrand
                    )
                ) {
                    return true
                }
            }
        }
        return false
    }

    private fun cleanAndDeduplicateMoldEntries(
        rawEntries: List<String>,
        cardTitle: String
    ): List<String> {
        val prelim = ArrayList<String>(rawEntries.size)
        val distinctCardBrands = HashSet<String>()
        for (raw in rawEntries) {
            val cleaned = cleanCatalogModelName(raw) ?: continue
            prelim.add(cleaned)
            extractLeadingBrandToken(cleaned)?.let { distinctCardBrands.add(it) }
        }

        val titleBrand = extractLeadingBrandToken(
            SmartQueryEngine.normalizeCatalogModelLabel(LEADING_SKU_PREFIX_REGEX.replace(cardTitle, "").trim())
        )
        val inferredBrand = if (distinctCardBrands.size <= 1) titleBrand else null

        val out = ArrayList<String>(prelim.size)
        val seenKeys = HashSet<String>()
        for (cleaned in prelim) {
            val existingBrand = extractLeadingBrandToken(cleaned)
            val mentionsOtherBrandOrLine = containsAnyBrandOrDistinctLine(cleaned)
            val labeled = if (inferredBrand != null &&
                existingBrand == null &&
                !mentionsOtherBrandOrLine &&
                cleaned.any { it.isDigit() } &&
                cleaned.length <= 10
            ) {
                SmartQueryEngine.normalizeCanonicalChipLabel("$inferredBrand $cleaned").ifBlank { cleaned }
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
        val existingHasUniversalNote = existing.contains("(Universal Notch)", ignoreCase = true)
        val candHasUniversalNote = candidate.contains("(Universal Notch)", ignoreCase = true)
        if (candHasUniversalNote && !existingHasUniversalNote) return candidate
        if (existingHasUniversalNote && !candHasUniversalNote) return existing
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
        val withoutPrefix = LEADING_FOR_NOISE_REGEX.replace(
            LEADING_SKU_PREFIX_REGEX.replace(raw.trim(), "").trim(),
            ""
        )
        val translated = SmartQueryEngine.normalizeCatalogModelLabel(withoutPrefix)
        if (translated.isBlank()) return null
        val noGlassNoise = GLASS_NOISE_REGEX.replace(translated, " ")
        val canonical = SmartQueryEngine.normalizeCanonicalChipLabel(noGlassNoise)
        if (canonical.length < 2 || canonical.length > 64) return null
        if (!canonical.any { it.isLetter() }) return null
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
        extraSelfModels: List<String> = emptyList(),
        limit: Int
    ): List<String> {
        val out = ArrayList<String>(limit.coerceAtMost(128))
        val seen = HashSet<String>()
        val selfKeys = (listOf(searchedModel) + extraSelfModels)
            .map { SmartQueryEngine.normalizeModelKeyForMatch(it) }
            .filter { it.isNotEmpty() }
            .toSet()

        fun addIfNew(model: String) {
            if (out.size >= limit) return
            val cleaned = cleanCatalogModelName(model) ?: return
            val key = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
            if (key.length >= 2 && key !in selfKeys && seen.add(key)) {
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
     * Layer 4: Free Keyless Web Retail Consensus (DuckDuckGo HTML snippet check).
     * Zero API keys, zero tokens, LruCache-backed, 3.5s cap, gracefully skipped if offline or throttled.
     * Extracts co-listed phone models from retail glass titles/descriptions that explicitly mention
     * the exact searched phone model; candidates are then gated by strict physical dimension validation.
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
                    extractRetailConsensusModels(html, cleanTarget, cacheKey)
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
        searchedModel: String,
        searchedKey: String
    ): List<String> {
        val doc = Jsoup.parse(html)
        val resultBlocks = doc.select(".result, .web-result")
        if (resultBlocks.isEmpty()) return emptyList()

        val freqMap = LinkedHashMap<String, Pair<String, Int>>()
        val searchedNoBrand = SmartQueryEngine.normalizeModelKeyForMatch(
            SmartQueryEngine.dropLeadingBrand(searchedModel)
        )

        for (block in resultBlocks.take(10)) {
            val titleText = block.selectFirst("a.result__a")?.text().orEmpty()
            val snippetText = block.selectFirst(".result__snippet")?.text().orEmpty()
            val combined = "$titleText • $snippetText"
            if (combined.length < 10) continue

            // Strict word-boundary match: "T5 PRO" must NOT match "T5" or "T5X", and "T5" must NOT match "T5 PRO"
            if (!SmartQueryEngine.containsExactModelWordBoundary(combined, searchedModel)) {
                continue
            }

            // Must look like a tempered glass / screen protector listing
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
                val candKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
                if (candKey.length < 4 || candKey == searchedKey || !seenInBlock.add(candKey)) continue
                if (!cleaned.any(Char::isDigit)) continue
                // Strictly reject same-series variant collisions (T5 vs T5 Pro vs T5x) and tier/screen clashes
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

    /**
     * Stage 3: Keyless public display-spec lookup (Wikipedia MediaWiki API + GSMArena public search).
     * Strict 3s timeout, cached in LruCache, zero API keys required.
     */
    private suspend fun lookupPublicDisplaySpec(query: String): DisplaySpecProfile? {
        val cacheKey = SmartQueryEngine.normalizeModelKeyForMatch(query)
        if (cacheKey.length < 3) return null
        displaySpecCache.get(cacheKey)?.let { return it }

        val client = NetworkHelper.createShortTimeoutClient(timeoutSeconds = DISPLAY_SPEC_TIMEOUT_SECONDS)

        val wikiSpec = fetchDisplaySpecFromWikipedia(client, query)
        if (wikiSpec != null) {
            displaySpecCache.put(cacheKey, wikiSpec)
            return wikiSpec
        }

        currentCoroutineContext().ensureActive()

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
                parseSpecFromText(snippet)?.let { return it }
                firstTitle
            }

            if (pageTitle.isBlank()) return null
            if (SmartQueryEngine.fuzzyScore(query, pageTitle) < 0.35) return null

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
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", "https://www.gsmarena.com/")
                .build()

            val detailHref = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null
                val doc = Jsoup.parse(html, "https://www.gsmarena.com/")
                val links = doc.select("div.makers ul li a")
                val brRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
                var bestHref: String? = null
                var bestScore = 0.0
                for (a in links.take(8)) {
                    val labelEl = a.selectFirst("strong span") ?: a.selectFirst("span") ?: a
                    val name = Jsoup.parse(labelEl.html().replace(brRegex, " ")).text().trim()
                    val score = SmartQueryEngine.fuzzyScore(query, name)
                    if (score > bestScore) {
                        bestScore = score
                        bestHref = a.absUrl("href").ifBlank { a.attr("href") }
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
        val searchedKey = SmartQueryEngine.normalizeModelKeyForMatch(searchedModel)
        val rankedFamilies = DISPLAY_GLASS_FAMILIES
            .filter { it.isCurved == spec.isCurved } // Never mix flat and curved screens!
            .map { family ->
                val sizeDiff = abs(family.inches - spec.inches)
                val cutoutPenalty = if (family.cutout == spec.cutout) 0.0 else 0.14
                family to (sizeDiff + cutoutPenalty)
            }
            .filter { it.second <= 0.16 }
            .sortedBy { it.second }

        val result = ArrayList<String>(8)
        val seen = HashSet<String>()
        for ((family, _) in rankedFamilies.take(2)) {
            for (model in family.referenceModels) {
                if (SmartQueryEngine.hasTierOrScreenConflict(searchedModel, model) &&
                    !SmartQueryEngine.areVerifiedTwins(searchedModel, model)
                ) {
                    continue
                }
                val key = SmartQueryEngine.normalizeModelKeyForMatch(model)
                if (key != searchedKey && seen.add(key)) {
                    result.add("$model$DISPLAY_MATCH_SUFFIX")
                    if (result.size >= 8) break
                }
            }
            if (result.size >= 8) break
        }
        return result
    }
}
