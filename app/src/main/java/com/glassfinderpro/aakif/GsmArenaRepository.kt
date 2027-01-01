package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

private const val GSM_TAG = "GsmArenaRepository"
private const val GSM_BASE_URL = "https://www.gsmarena.com/"
private const val SMARTPRIX_BASE_URL = "https://www.smartprix.com/"
private const val DEVICESPECS_BASE_URL = "https://www.devicespecifications.com/"
private const val WIKIMEDIA_API_URL = "https://en.wikipedia.org/w/api.php"
private const val GSM_USER_AGENT = "Mozilla/5.0"
private const val SMARTPRIX_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36"
private const val WIKIMEDIA_USER_AGENT = "GlassFinder-Android/1.0 (contact@glassfinder.app)"
private const val GSM_SCRAPER_TIMEOUT_MS = 4_000L
private const val CASCADE_SOURCE_TIMEOUT_MS = 4_000L
private const val HEIGHT_TOLERANCE_MM = 0.20
private const val WIDTH_TOLERANCE_MM = 0.15
private const val DISPLAY_INCHES_TOLERANCE = 0.03

private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val MULTI_WHITESPACE_REGEX = Regex("""\s+""")
private val TOKEN_SPLIT_REGEX = Regex("""[\s\-/+]+""")
private val SERIES_DIGIT_SPLIT_REGEX = Regex("""^([a-zA-Z]+)(\d+.*)$""")
private val GSM_DIRECT_DEVICE_URL_REGEX = Regex("""-\d+\.php(?:\?.*)?$""", RegexOption.IGNORE_CASE)
private val GSM_BODY_DIMENSIONS_REGEX = Regex(
    """(\d{2,3}(?:\.\d+)?)\s*[x×]\s*(\d{2,3}(?:\.\d+)?)\s*[x×]\s*\d""",
    RegexOption.IGNORE_CASE
)
private val GSM_DISPLAY_INCHES_REGEX = Regex("""(\d+(?:\.\d+)?)\s*inches""", RegexOption.IGNORE_CASE)
private val DIMENSIONS_MM_REGEX = Regex("""(\d{2,3}(?:\.\d{1,2})?)\s*[x×]\s*(\d{2,3}(?:\.\d{1,2})?)(?:\s*[x×]\s*(\d{1,2}(?:\.\d{1,2})?))?""")
private val HEIGHT_FIELD_MM_REGEX = Regex("""(?i)\bheight\b[^0-9]{0,20}(\d{2,3}(?:\.\d{1,2})?)\s*mm""")
private val WIDTH_FIELD_MM_REGEX = Regex("""(?i)\bwidth\b[^0-9]{0,20}(\d{2,3}(?:\.\d{1,2})?)\s*mm""")
private val DEVICESPECS_TITLE_SUFFIX_REGEX = Regex("""(?i)\s*[-–|]\s*specifications.*$""")
private val SMARTPRIX_TITLE_SUFFIX_REGEX = Regex("""(?i)\s*(?:price\s+in\s+india.*|full\s+specs.*|specifications.*|\(\d+\s*gb\s+ram.*)\s*$""")
private val DISPLAY_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*(?:inches|inch|["”″])""", RegexOption.IGNORE_CASE)
private val DIAGONAL_SIZE_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*(?:inches|inch|in\b|["”″])""", RegexOption.IGNORE_CASE)
private val WIKI_INCH_REGEX = Regex("""(\d\.\d{1,2})\s*-?\s*inch""", RegexOption.IGNORE_CASE)
private val QUICK_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*(?:["”″]|-?\s*inch(?:es)?)""", RegexOption.IGNORE_CASE)
private val QUICK_YEAR_REGEX = Regex("""\b(202[0-6]|201[89])\b""")
private val MODEL_YEAR_EXACT_REGEX = Regex("""\b(201\d|202\d)\b""")
private val MODEL_REGION_TAG_REGEX = Regex("""\((india|indian|china|cn|global|eu|us|intl|international)\)""", RegexOption.IGNORE_CASE)
private val GSM_RELEASE_ID_REGEX = Regex("""-(\d{3,6})\.php""", RegexOption.IGNORE_CASE)
private const val EXTREME_DISPLAY_MISMATCH_INCHES = 0.45
private val SCREEN_AREA_CM2_REGEX = Regex("""(\d{2,3}(?:\.\d{1,2})?)\s*cm2""", RegexOption.IGNORE_CASE)
private val BODY_RATIO_PCT_REGEX = Regex("""~?\s*(\d{2}(?:\.\d{1,2})?)%\s*screen-to-body""", RegexOption.IGNORE_CASE)
private val CURVED_DISPLAY_EXPLICIT_REGEX = Regex(
    """(?i)\b(3d\s*curved|quad[- ]?curved|micro[- ]?curved|curved|2\.5d|waterfall|dual[- ]?edge|edge)\b"""
)
private val FLAT_DISPLAY_EXPLICIT_REGEX = Regex(
    """(?i)\bflat\b"""
)
private val DISPLAY_PANEL_REGEX = Regex(
    """(?i)\b(LTPO\s+AMOLED|Dynamic\s+AMOLED(?:\s+2X)?|Super\s+AMOLED|Fluid\s+AMOLED|AMOLED|P-OLED|POLED|OLED|LTPS\s+IPS\s+LCD|IPS\s+LCD|PLS\s+LCD|TFT\s+LCD|TFT)\b"""
)
private val PILL_SPEC_REGEX = Regex("""(?i)\b(dynamic\s+island|pill[- ]?shaped|capsule\s+cutout|magic\s+capsule|dual\s+punch)\b""")
private val WATERDROP_SPEC_REGEX = Regex("""(?i)\b(water\s*drop|dew\s*drop|tear\s*drop|v[- ]?notch|u[- ]?notch|infinity[- ]?v|infinity[- ]?u|mini[- ]?drop)\b""")
private val NOTCH_SPEC_REGEX = Regex("""(?i)\b(wide\s+notch|face\s+id\s+notch|display\s+notch)\b""")
private val PUNCH_EXPLICIT_REGEX = Regex("""(?i)\b(punch[- ]?hole|hole[- ]?punch|pinhole|infinity[- ]?o)\b""")
private val KNOWN_AS_PHRASE_REGEX = Regex("""(?i)(?:also\s+known\s+as|known\s+as|rebranded\s+as|sold\s+as)\s+([^.;()]+)""")
private val KNOWN_AS_SPLIT_REGEX = Regex("""\s*(?:,|/|;|\band\b|\bor\b)\s*""", RegexOption.IGNORE_CASE)
private val KNOWN_AS_REGION_REGEX = Regex("""(?i)\s+in\s+[a-z\s]+$""")
private val MODEL_CODE_SPLIT_REGEX = Regex("""\s*[,;/|]\s*""")
private val MODEL_CODE_VALID_REGEX = Regex("""^[A-Za-z0-9][A-Za-z0-9\-\s]{2,28}$""")
private val RESOLUTION_VALUE_REGEX = Regex("""(\d{3,4})\s*[x×]\s*(\d{3,4})\s*(?:pixels?|px)?""", RegexOption.IGNORE_CASE)
private val REFRESH_RATE_HZ_REGEX = Regex("""\b(60|90|120|144|165|240)\s*Hz\b""", RegexOption.IGNORE_CASE)
private val BATTERY_MAH_REGEX = Regex("""\b(\d{3,5})\s*mAh\b""", RegexOption.IGNORE_CASE)
private val CAMERA_LENS_MP_REGEX = Regex("""(\d+(?:\.\d+)?)\s*MP(?:\s*ƒ/[\d.]+)?(?:\s*\(([^)]+)\))?""", RegexOption.IGNORE_CASE)
private val INR_PRICE_TEXT_REGEX = Regex("""₹\s*[\d,]+""")
private val WEIGHT_GRAMS_REGEX = Regex("""\b(\d{2,4}(?:\.\d+)?)\s*g\b""", RegexOption.IGNORE_CASE)
private val MEMORY_RAM_PAIR_REGEX = Regex("""(?i)\b(\d+\s*GB)\s*RAM[,\s]+(\d+\s*(?:GB|TB))\s*(?:inbuilt|storage|rom)?\b""")
private val GSM_STATUS_DATE_REGEX = Regex("""(?i)(?:Available\.?\s*Released|Released|Coming\s*soon\.?\s*Exp\.?\s*release)\s*([^.;]+)""")
private val NON_DEVICE_HREF_REGEX = Regex(
    """(?i)(news|reviews|makers|search|glossary|compare|contact|privacy|terms|tipus|deals|coverage|network-bands|rumored|piccmp|vidcmp|battery-test)""",
    RegexOption.IGNORE_CASE
)
private val PHOTO_PAREN_STRIP_REGEX = Regex("""\s*(?:\([^()]*\)|\[[^\[\]]*])\s*""")
private val PHOTO_TRAILING_NET_REGEX = Regex("""\s+\b(4G|5G)\b\s*$""", RegexOption.IGNORE_CASE)
private val PHOTO_STANDARD_SUFFIX_REGEX = Regex("""\s+\bStandard\b(?:\s+Edition)?""", RegexOption.IGNORE_CASE)
private val PHOTO_MOTO_PREFIX_REGEX = Regex("""^moto\s+""", RegexOption.IGNORE_CASE)
private const val NEGATIVE_MISS_TTL_MS = 12L * 60L * 60L * 1_000L // 12 hours
private val KNOWN_BRAND_TOKENS = setOf(
    "apple", "iphone", "ipad", "samsung", "galaxy", "xiaomi", "redmi", "poco",
    "vivo", "iqoo", "oppo", "realme", "oneplus", "motorola", "moto", "nothing",
    "cmf", "tecno", "infinix", "itel", "honor", "huawei", "lenovo", "google",
    "pixel", "lava", "nokia", "hmd", "sony", "xperia", "asus", "rog", "nubia",
    "zte", "meizu", "sharp", "htc", "alcatel", "tcl", "microsoft", "surface"
)

enum class DeviceTypeFilter(val label: String) {
    ALL("All"),
    PHONE("Phones"),
    TABLET("Tablets")
}

@Immutable
data class AutocompletePhoneItem(
    val modelKey: String,
    val model: String,
    val brand: String,
    val imageUrl: String,
    val gsmArenaUrl: String = "",
    val deviceType: String = DeviceSpecEntity.DEVICE_TYPE_PHONE,
    val displayInches: Double = 0.0,
    val heightMm: Double = 0.0,
    val widthMm: Double = 0.0,
    val specSnippet: String = "",
    val isCached: Boolean = false,
    val cachedSpec: DeviceSpecEntity? = null
) {
    fun isTablet(): Boolean =
        deviceType.equals(DeviceSpecEntity.DEVICE_TYPE_TABLET, ignoreCase = true) ||
            displayInches >= 7.8 ||
            DeviceSpecEntity.inferDeviceType(model, displayInches) == DeviceSpecEntity.DEVICE_TYPE_TABLET

    fun specPillLabel(): String {
        val parts = ArrayList<String>(2)
        if (displayInches > 4.0) {
            parts.add(String.format(Locale.US, "%.2f\"", displayInches).replace(".00\"", "\""))
        }
        val validDims = if (isTablet()) {
            heightMm in 180.0..360.0 && widthMm in 110.0..260.0
        } else {
            heightMm in 110.0..205.0 && widthMm in 50.0..105.0
        }
        if (validDims) {
            parts.add(String.format(Locale.US, "%.1f×%.1fmm", heightMm, widthMm))
        }
        if (parts.isEmpty() && specSnippet.isNotBlank()) {
            return specSnippet
        }
        return parts.joinToString(" • ")
    }
}

typealias DeviceSuggestion = AutocompletePhoneItem

@Immutable
data class DeviceCacheSyncProgress(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val currentModel: String = "",
    val statusMessage: String = "Live GSMArena lookup active"
)

/**
 * 100% Dynamic Live GSMArena Repository for Glass Finder by AAKIF:
 * - Zero pre-bundled offline model JSON files and zero hardcoded device catalogs
 * - Queries GSMArena's official sQuickSearch=yes endpoint (with <br>-safe HTML parsing) and
 *   res.php3?sSearch= fallback with progressive prefix trimming
 * - Maintains a lightweight 200-entry in-memory LruCache + Room DeviceSpecDao cache strictly
 *   for devices the user has searched or selected during use
 */
class GsmArenaRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dao: DeviceSpecDao by lazy { AppDatabase.getDatabase(appContext).deviceSpecDao() }

    @Volatile
    private var legacySeedsPurged = false

    /** Lightweight in-memory CookieJar to preserve GSMArena & spec site session cookies. */
    private val inMemoryCookieJar: CookieJar by lazy {
        object : CookieJar {
            private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()

            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val now = System.currentTimeMillis()
                val existing = cookieStore[url.host].orEmpty()
                    .filter { it.expiresAt > now && cookies.none { fresh -> fresh.name == it.name } }
                val activeFresh = cookies.filter { it.expiresAt > now }
                cookieStore[url.host] = existing + activeFresh
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val now = System.currentTimeMillis()
                return cookieStore[url.host].orEmpty().filter { it.expiresAt > now }
            }
        }
    }

    /** Fast 5000ms client for live GSMArena res.php3 / quicksearch with redirect handling & CookieJar. */
    private val gsmSearchClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .cookieJar(inMemoryCookieJar)
            .connectTimeout(GSM_SCRAPER_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(GSM_SCRAPER_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(GSM_SCRAPER_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Dedicated 5000ms client for GSMArena device spec pages with followRedirects(true) & CookieJar. */
    private val gsmDetailClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .cookieJar(inMemoryCookieJar)
            .connectTimeout(GSM_SCRAPER_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(GSM_SCRAPER_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(GSM_SCRAPER_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Caches up to 200 live autocomplete queries for instant repeat lookups. */
    private val liveSearchCache = object : LruCache<String, List<AutocompletePhoneItem>>(200) {}

    /** Caches up to 200 resolved DeviceSpecEntity records in memory for 0ms repeat hits. */
    private val specLruCache = object : LruCache<String, DeviceSpecEntity>(200) {}

    /** Tracks failed lookups for 12h so scrolling never re-hits HTTP repeatedly. */
    private val negativeMissCache = ConcurrentHashMap<String, Long>()

    /** Deduplicates concurrent HTTP fetches per normalized model key. */
    private val inFlightFetches = ConcurrentHashMap<String, CompletableDeferred<DeviceSpecEntity?>>()

    /** Bounds parallel live spec/photo HTTP fetches across Spare Parts & grids. */
    private val liveFetchSemaphore = Semaphore(permits = 4)

    private val _syncProgress = MutableStateFlow(DeviceCacheSyncProgress())
    val syncProgress: StateFlow<DeviceCacheSyncProgress> = _syncProgress.asStateFlow()
    private var syncJob: Job? = null

    fun observeCachedDeviceCount(): Flow<Int> = dao.observeCount()

    fun observeDeviceByKey(modelKey: String): Flow<DeviceSpecEntity?> = dao.observeByKey(modelKey)

    /**
     * One-time cleanup on upgrade: deletes any legacy pre-bundled offline seed rows so Room
     * contains exclusively devices fetched live from GSMArena during user searches.
     */
    suspend fun purgeLegacyOfflineSeedsOnce() = withContext(Dispatchers.IO) {
        if (legacySeedsPurged) return@withContext
        try {
            dao.purgeLegacyOfflineSeeds()
            legacySeedsPurged = true
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "Legacy seed cleanup skipped: ${t.message}")
        }
    }

    /**
     * Searches ONLY previously looked-up / user-selected devices stored in Room DeviceSpecDao.
     * Used to surface instant `CACHED` hits alongside live GSMArena autocomplete results.
     */
    suspend fun searchCachedAutocomplete(
        query: String,
        limit: Int = 10,
        filter: DeviceTypeFilter = DeviceTypeFilter.ALL
    ): List<AutocompletePhoneItem> = withContext(Dispatchers.IO) {
        purgeLegacyOfflineSeedsOnce()
        val rawTrimmed = query.trim()
        val cleaned = SmartQueryEngine.normalizeQueryForAi(rawTrimmed).coreQuery.ifBlank { rawTrimmed }
        if (cleaned.length < 2) return@withContext emptyList()

        val compactKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
        if (compactKey.length < 2) return@withContext emptyList()

        val rows = when (filter) {
            DeviceTypeFilter.ALL -> dao.searchDevices(query = cleaned, compactKey = compactKey, limit = 30)
            DeviceTypeFilter.PHONE -> dao.searchDevicesByType(
                query = cleaned,
                compactKey = compactKey,
                deviceType = DeviceSpecEntity.DEVICE_TYPE_PHONE,
                limit = 30
            )
            DeviceTypeFilter.TABLET -> dao.searchDevicesByType(
                query = cleaned,
                compactKey = compactKey,
                deviceType = DeviceSpecEntity.DEVICE_TYPE_TABLET,
                limit = 30
            )
        }
        val items = rows.map { row ->
            AutocompletePhoneItem(
                modelKey = row.modelKey,
                model = row.model,
                brand = row.brand.ifBlank { extractBrandFromModel(row.model) },
                imageUrl = row.imageUrl,
                gsmArenaUrl = row.gsmArenaUrl,
                deviceType = row.formattedDeviceTypeLabel(),
                displayInches = row.displayInches,
                heightMm = row.heightMm,
                widthMm = row.widthMm,
                isCached = true,
                cachedSpec = row
            )
        }
        rankAutocompleteItems(items, cleaned, limit)
    }

    /**
     * Ranks autocomplete items by model/series token relevance (scoring model/series tokens 10×
     * higher than brand-only tokens) so exact & prefix model matches always stay at the top.
     */
    fun rankAutocompleteItems(
        items: List<AutocompletePhoneItem>,
        rawQuery: String,
        limit: Int = 25
    ): List<AutocompletePhoneItem> {
        val qLower = rawQuery.trim().lowercase(Locale.ROOT)
        val qCompact = SmartQueryEngine.normalizeModelKeyForMatch(rawQuery)
        if (qLower.isEmpty()) return items.take(limit)

        val qTokens = qLower.split(TOKEN_SPLIT_REGEX).filter { it.isNotBlank() }
        val modelTokens = qTokens.filterIndexed { idx, token ->
            token.any(Char::isDigit) || (idx > 0 && token !in KNOWN_BRAND_TOKENS)
        }
        val brandTokens = qTokens.filter { it in KNOWN_BRAND_TOKENS }

        return items
            .distinctBy { it.modelKey }
            .sortedWith(
                compareByDescending<AutocompletePhoneItem> {
                    computeRelevanceScore(
                        item = it,
                        qLower = qLower,
                        qCompact = qCompact,
                        modelTokens = modelTokens,
                        brandTokens = brandTokens
                    )
                }
                    .thenBy { it.model.length }
                    .thenBy { it.model.lowercase(Locale.ROOT) }
            )
            .take(limit)
    }

    private fun computeRelevanceScore(
        item: AutocompletePhoneItem,
        qLower: String,
        qCompact: String,
        modelTokens: List<String>,
        brandTokens: List<String>
    ): Int {
        val fullLower = item.model.trim().lowercase(Locale.ROOT)
        val noBrand = SmartQueryEngine.dropLeadingBrand(item.model).trim().lowercase(Locale.ROOT)
        val fullCompact = SmartQueryEngine.normalizeModelKeyForMatch(item.model)
        val noBrandCompact = SmartQueryEngine.normalizeModelKeyForMatch(noBrand)
        val words = fullLower.split(TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }
        val noBrandWords = noBrand.split(TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }
        val aliases = item.cachedSpec?.knownAsList().orEmpty()

        var score = 0

        // Exact match wins immediately
        if (fullLower == qLower || noBrand == qLower || fullCompact == qCompact || noBrandCompact == qCompact) {
            score += 10_000
        }
        if (noBrand.startsWith(qLower) || (qCompact.length >= 2 && noBrandCompact.startsWith(qCompact))) {
            score += 4_500
        }
        if (fullLower.startsWith(qLower) || (qCompact.length >= 2 && fullCompact.startsWith(qCompact))) {
            score += 3_500
        }

        // Model/series tokens carry 10x weight over brand tokens
        var matchedModelTokenCount = 0
        for (mt in modelTokens) {
            val seriesPrefix = SERIES_DIGIT_SPLIT_REGEX.find(mt)?.groupValues?.getOrNull(1)
            when {
                noBrandWords.any { it == mt } || words.any { it == mt } -> {
                    score += 2_200
                    matchedModelTokenCount++
                }
                noBrandWords.any { it.startsWith(mt) } || words.any { it.startsWith(mt) } -> {
                    score += 1_500
                    matchedModelTokenCount++
                }
                !seriesPrefix.isNullOrEmpty() && noBrandWords.any {
                    it.startsWith(seriesPrefix) && it.any(Char::isDigit)
                } -> {
                    score += 1_000
                    matchedModelTokenCount++
                }
                noBrandCompact.contains(mt) -> {
                    score += 600
                    matchedModelTokenCount++
                }
            }
        }

        if (modelTokens.isNotEmpty() && matchedModelTokenCount == 0) {
            score -= 1_200
        }

        // Brand tokens carry modest 1x weight
        for (bt in brandTokens) {
            if (words.any { it == bt } || item.brand.equals(bt, ignoreCase = true)) {
                score += 180
            }
        }

        // Alias match bonus
        if (aliases.any { alias ->
                val aLower = alias.lowercase(Locale.ROOT)
                aLower == qLower || aLower.startsWith(qLower)
            }
        ) {
            score += 900
        }

        // Slight preference for items with product photo ready
        if (item.imageUrl.isNotBlank()) score += 40
        // Slight preference for cached items that already have dimensions
        if (item.isCached && item.cachedSpec?.hasValidDimensions() == true) score += 60

        return score
    }

    /**
     * Builds progressively trimmed queries so unrecognized or in-progress multi-word queries
     * continuously return real selectable GSMArena devices:
     * - "vivo X200 Pro Ultra" -> ["vivo X200 Pro Ultra", "vivo X200 Pro", "vivo X200"]
     * - "vivo X500" -> ["vivo X500", "vivo X50", "vivo X"]
     */
    private fun buildProgressiveQueries(cleanedQuery: String): List<String> {
        val tokens = cleanedQuery.trim().split(MULTI_WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()

        val out = LinkedHashSet<String>()
        out.add(tokens.joinToString(" "))

        // Progressive trailing word trimming (e.g., "vivo X200 Pro Ultra" -> "vivo X200 Pro" -> "vivo X200")
        for (len in (tokens.size - 1) downTo 1) {
            val candidate = tokens.take(len).joinToString(" ").trim()
            if (candidate.length >= 2) {
                out.add(candidate)
            }
            if (out.size >= 4) break
        }

        // Smart series-prefix trim on last alphanumeric model token (e.g. "vivo X500" -> "vivo X")
        val lastToken = tokens.last()
        val seriesMatch = SERIES_DIGIT_SPLIT_REGEX.find(lastToken)
        if (seriesMatch != null && tokens.size >= 2) {
            val letters = seriesMatch.groupValues[1]
            val digits = seriesMatch.groupValues[2]
            val prefixTokens = tokens.dropLast(1).joinToString(" ")
            if (digits.length >= 3) {
                out.add("$prefixTokens $letters${digits.dropLast(1)}".trim())
            }
            out.add("$prefixTokens $letters".trim())
        }

        return out.take(5).toList()
    }

    /**
     * Multi-source live device discovery cascade:
     * 1) Checks in-memory LruCache (`liveSearchCache`).
     * 2) Queries GSMArena (CookieJar + mobile Chrome headers, immediately skips on 403/429).
     * 3) Falls back to DeviceSpecifications + PhonesData + Wikimedia when GSMArena is blocked or empty.
     */
    suspend fun searchDevices(query: String, limit: Int = 25): List<AutocompletePhoneItem> =
        searchLiveAutocomplete(query, limit)

    suspend fun searchLiveAutocomplete(query: String, limit: Int = 25): List<AutocompletePhoneItem> =
        withContext(Dispatchers.IO) {
            val cleaned = SmartQueryEngine.normalizeQueryForAi(query).coreQuery.ifBlank { query.trim() }
            if (cleaned.length < 2) return@withContext emptyList()

            val fullCacheKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
            liveSearchCache.get(fullCacheKey)?.let { cached ->
                return@withContext rankAutocompleteItems(cached, cleaned, limit)
            }

            val gsmBlocked = AtomicBoolean(false)
            val progressiveQueries = buildProgressiveQueries(cleaned)
            val gsmResolved = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS + 1_200L) {
                for (candidate in progressiveQueries) {
                    currentCoroutineContext().ensureActive()
                    if (gsmBlocked.get()) break
                    val candKey = SmartQueryEngine.normalizeModelKeyForMatch(candidate)
                    if (candKey.length < 2) continue

                    liveSearchCache.get(candKey)?.takeIf { it.isNotEmpty() }?.let { cachedHits ->
                        if (candKey != fullCacheKey) {
                            liveSearchCache.put(fullCacheKey, cachedHits)
                        }
                        return@withTimeoutOrNull cachedHits
                    }

                    val hits = raceLiveGsmEndpoints(candidate, limit, gsmBlocked)
                    if (hits.isNotEmpty()) {
                        liveSearchCache.put(candKey, hits)
                        if (candKey != fullCacheKey) {
                            liveSearchCache.put(fullCacheKey, hits)
                        }
                        return@withTimeoutOrNull hits
                    }
                    if (gsmBlocked.get()) break
                }
                emptyList()
            }.orEmpty()

            if (gsmResolved.isNotEmpty()) {
                return@withContext rankAutocompleteItems(gsmResolved, cleaned, limit)
            }

            // Secondary live search cascade when GSMArena is blocked (403/429) or returns 0 hits
            val fallbackHits = ArrayList<AutocompletePhoneItem>(limit)
            val deviceSpecsHits = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                searchDeviceSpecificationsCards(cleaned, limit.coerceAtMost(10))
            }.orEmpty()
            fallbackHits.addAll(deviceSpecsHits)

            if (fallbackHits.isEmpty()) {
                val wikiSpec = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                    fetchSpecFromWikipedia(cleaned)
                }
                if (wikiSpec != null) {
                    fallbackHits.add(
                        AutocompletePhoneItem(
                            modelKey = wikiSpec.modelKey,
                            model = wikiSpec.model,
                            brand = wikiSpec.brand,
                            imageUrl = wikiSpec.imageUrl,
                            gsmArenaUrl = "",
                            deviceType = wikiSpec.formattedDeviceTypeLabel(),
                            displayInches = wikiSpec.verifiedInches?.toDouble() ?: wikiSpec.displayInches,
                            heightMm = wikiSpec.verifiedHeightMm?.toDouble() ?: wikiSpec.heightMm,
                            widthMm = wikiSpec.verifiedWidthMm?.toDouble() ?: wikiSpec.widthMm,
                            specSnippet = wikiSpec.formattedDimensionsBadge(),
                            isCached = false,
                            cachedSpec = wikiSpec
                        )
                    )
                }
            }

            val rankedFallback = rankAutocompleteItems(fallbackHits, cleaned, limit)
            if (rankedFallback.isNotEmpty()) {
                liveSearchCache.put(fullCacheKey, rankedFallback)
            }
            rankedFallback
        }

    /**
     * Queries GSMArena's sQuickSearch and res.php3 endpoints concurrently via coroutineScope { async },
     * returning immediately as soon as either responds with valid device items, and immediately
     * tripping `gsmBlocked` on HTTP 403/429 so we skip directly to Source 2 without waiting.
     */
    private suspend fun raceLiveGsmEndpoints(
        candidate: String,
        limit: Int,
        gsmBlocked: AtomicBoolean
    ): List<AutocompletePhoneItem> = coroutineScope {
        if (gsmBlocked.get()) return@coroutineScope emptyList()
        val encoded = URLEncoder.encode(candidate, "UTF-8")
        val quickUrl = "${GSM_BASE_URL}results.php3?sQuickSearch=yes&sName=$encoded"
        val fullSearchUrl = "${GSM_BASE_URL}res.php3?sSearch=$encoded"

        val firstNonEmpty = CompletableDeferred<List<AutocompletePhoneItem>>()
        val remaining = AtomicInteger(2)

        val quickJob = async(Dispatchers.IO) {
            val hits = fetchSearchListFromUrl(quickUrl, limit, gsmBlocked)
            if (hits.isNotEmpty()) {
                firstNonEmpty.complete(hits)
            } else if (gsmBlocked.get() || remaining.decrementAndGet() == 0) {
                firstNonEmpty.complete(emptyList())
            }
            hits
        }

        val fullJob = async(Dispatchers.IO) {
            val hits = fetchSearchListFromUrl(fullSearchUrl, limit, gsmBlocked)
            if (hits.isNotEmpty()) {
                firstNonEmpty.complete(hits)
            } else if (gsmBlocked.get() || remaining.decrementAndGet() == 0) {
                firstNonEmpty.complete(emptyList())
            }
            hits
        }

        val winner = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
            firstNonEmpty.await()
        }.orEmpty()

        quickJob.cancel()
        fullJob.cancel()
        winner
    }

    private fun normalizeGsmUrl(rawUrl: String): String =
        normalizeAbsoluteUrl(rawUrl, GSM_BASE_URL)

    private fun normalizeAbsoluteUrl(rawUrl: String, baseUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> "${baseUrl.trimEnd('/')}/${trimmed.trimStart('/')}"
        }
    }

    /**
     * Parses GSMArena `results.php3?sQuickSearch=yes&sName=...` (`<span>Brand<br>Model</span>`),
     * `res.php3?sSearch=...` (`<strong><span>Model</span></strong>`), AND direct 302 redirects
     * onto a GSMArena device specification page (`h1.specs-phone-name-title`).
     * Immediately sets `gsmBlocked` on HTTP 403 or 429.
     */
    private fun fetchSearchListFromUrl(
        url: String,
        limit: Int,
        gsmBlocked: AtomicBoolean
    ): List<AutocompletePhoneItem> {
        if (gsmBlocked.get()) return emptyList()
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", GSM_BASE_URL)
                .build()

            gsmSearchClient.newCall(req).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) {
                    gsmBlocked.set(true)
                    Log.w(GSM_TAG, "GSMArena HTTP ${resp.code} on $url — skipping immediately to Source 2")
                    return emptyList()
                }
                if (!resp.isSuccessful) return emptyList()
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return emptyList()

                val finalUrl = normalizeGsmUrl(resp.request.url.toString())
                val doc = Jsoup.parse(html, finalUrl.ifBlank { GSM_BASE_URL })

                // Handle direct 302 redirect from sQuickSearch/sSearch straight to device spec page
                if (doc.selectFirst("h1.specs-phone-name-title") != null) {
                    val directSpec = parseDeviceSpecDocument(doc, finalUrl, null)
                    if (directSpec != null) {
                        val quickSnippet = buildString {
                            if (directSpec.displayInches > 4.0) {
                                append(String.format(Locale.US, "%.2f\"", directSpec.displayInches).replace(".00\"", "\""))
                            }
                            if (directSpec.hasValidDimensions()) {
                                if (isNotEmpty()) append(" • ")
                                append(String.format(Locale.US, "%.1f×%.1fmm", directSpec.heightMm, directSpec.widthMm))
                            }
                        }
                        return listOf(
                            AutocompletePhoneItem(
                                modelKey = directSpec.modelKey,
                                model = directSpec.model,
                                brand = directSpec.brand.ifBlank { extractBrandFromModel(directSpec.model) },
                                imageUrl = directSpec.imageUrl,
                                gsmArenaUrl = directSpec.gsmArenaUrl,
                                deviceType = directSpec.formattedDeviceTypeLabel(),
                                displayInches = directSpec.displayInches,
                                heightMm = directSpec.heightMm,
                                widthMm = directSpec.widthMm,
                                specSnippet = quickSnippet,
                                isCached = false,
                                cachedSpec = directSpec
                            )
                        )
                    }
                }

                val items = ArrayList<AutocompletePhoneItem>(limit)
                val seen = HashSet<String>()

                val anchors = doc.select("div.makers ul li a, div.makers a")
                for (a in anchors) {
                    val href = a.attr("href").trim()
                    if (href.isBlank() || href.startsWith("#") || !href.contains(".php")) continue
                    if (NON_DEVICE_HREF_REGEX.containsMatchIn(href)) continue

                    val labelElement = a.selectFirst("strong span")
                        ?: a.selectFirst("span")
                        ?: a.selectFirst("strong")
                        ?: a
                    val rawLabelHtml = labelElement.html()
                    val normalizedName = Jsoup.parse(rawLabelHtml.replace(BR_TAG_REGEX, " "))
                        .text()
                        .replace(MULTI_WHITESPACE_REGEX, " ")
                        .trim()
                    if (normalizedName.length < 2) continue

                    val key = SmartQueryEngine.normalizeModelKeyForMatch(normalizedName)
                    if (key.length < 2 || !seen.add(key)) continue

                    val fullUrl = normalizeGsmUrl(
                        a.absUrl("href").ifBlank { href }
                    )

                    val imgEl = a.selectFirst("img")
                    val rawImgCandidate = imgEl?.absUrl("src")?.trim().orEmpty()
                        .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
                        .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
                        .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
                    val imgSrc = normalizeTrustedImageUrl(rawImgCandidate, GSM_BASE_URL)

                    val imgTitle = imgEl?.attr("title")?.trim().orEmpty()
                    val parsedInches = QUICK_INCHES_REGEX.find(imgTitle)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    val parsedYear = QUICK_YEAR_REGEX.find(imgTitle)?.groupValues?.getOrNull(1).orEmpty()
                    val quickSnippet = buildString {
                        if (parsedInches > 4.0) {
                            append(String.format(Locale.US, "%.2f\"", parsedInches).replace(".00\"", "\""))
                        }
                        if (parsedYear.isNotEmpty()) {
                            if (isNotEmpty()) append(" • ")
                            append(parsedYear)
                        }
                    }

                    val inferredFromTitle = DeviceSpecEntity.inferDeviceType(normalizedName, parsedInches)
                    val resolvedType = if (inferredFromTitle == DeviceSpecEntity.DEVICE_TYPE_TABLET ||
                        DeviceSpecEntity.inferDeviceType(imgTitle, parsedInches) == DeviceSpecEntity.DEVICE_TYPE_TABLET
                    ) {
                        DeviceSpecEntity.DEVICE_TYPE_TABLET
                    } else {
                        DeviceSpecEntity.DEVICE_TYPE_PHONE
                    }

                    items.add(
                        AutocompletePhoneItem(
                            modelKey = key,
                            model = normalizedName,
                            brand = extractBrandFromModel(normalizedName),
                            imageUrl = imgSrc,
                            gsmArenaUrl = fullUrl,
                            deviceType = resolvedType,
                            displayInches = parsedInches,
                            specSnippet = quickSnippet,
                            isCached = false
                        )
                    )
                    if (items.size >= limit) break
                }
                items
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "Live GSMArena search skipped ($url): ${t.message}")
            emptyList()
        }
    }

    /**
     * Resolves a phone or tablet's full specification using the direct Kotlin port of the
     * GSMArena `res.php3?sSearch=` scraper:
     * 0) Instant 0ms hit from in-memory LruCache or Room DeviceSpecDao when complete.
     * 1) Direct GSMArena `res.php3?sSearch=` scraper (followRedirects=true, 5000ms timeout,
     *    `User-Agent: Mozilla/5.0`, direct `-[0-9]+.php` redirect handling, exact variant link
     *    picker across `div.makers ul li a`, `a.lister-item[href*=.php]`, `a.article-link[href*=.php]`,
     *    `#specs-list` structured table parser, and automatic bare-model brand retry).
     * 2) Secondary fallbacks (DeviceSpecifications / Wikimedia) only if GSMArena is unavailable.
     */
    suspend fun getDeviceSpec(
        query: String,
        preferredDetailUrl: String? = null,
        forceRefresh: Boolean = false,
        resolvedBrandHint: String? = null,
        masterDisplayInches: Double? = null
    ): DeviceSpecEntity? = getOrFetchDeviceSpec(
        query = query,
        preferredDetailUrl = preferredDetailUrl,
        forceRefresh = forceRefresh,
        resolvedBrandHint = resolvedBrandHint,
        masterDisplayInches = masterDisplayInches
    )

    suspend fun getDeviceSpecBySlug(
        deviceSlug: String,
        title: String = "",
        fallbackImageUrl: String = ""
    ): DeviceSpecEntity? {
        val normalizedUrl = normalizeGsmUrl(deviceSlug)
        val fallbackTitle = title.trim().ifBlank {
            deviceSlug.substringAfterLast('/')
                .substringBefore('-')
                .replace('_', ' ')
                .trim()
        }
        val spec = getOrFetchDeviceSpec(
            query = fallbackTitle,
            preferredDetailUrl = normalizedUrl.ifBlank { null },
            forceRefresh = false
        ) ?: return null

        val trustedFallbackImg = normalizeTrustedImageUrl(fallbackImageUrl, GSM_BASE_URL)
        return if (!isTrustedDeviceImageUrl(spec.imageUrl) && trustedFallbackImg.isNotBlank()) {
            val enriched = spec.copy(imageUrl = trustedFallbackImg)
            withContext(Dispatchers.IO) {
                specLruCache.put(enriched.modelKey, enriched)
                dao.upsert(enriched)
            }
            prefetchImage(trustedFallbackImg)
            enriched
        } else {
            spec
        }
    }

    private fun DeviceSpecEntity.isCompleteSpec(): Boolean {
        val hasTrustedPhoto = isTrustedDeviceImageUrl(imageUrl)
        val hasVerifiedInches = (verifiedInches ?: displayInches.toFloat()) > 4.0f
        val hasExtendedSpecs = !processor.isNullOrBlank() ||
            !ramStorage.isNullOrBlank() ||
            !batteryCharging.isNullOrBlank() ||
            !rearCamera.isNullOrBlank() ||
            !indiaPrice.isNullOrBlank()
        return hasTrustedPhoto && hasVerifiedInches && hasValidDimensions() && hasExtendedSpecs
    }

    private fun sanitizeCachedSpec(spec: DeviceSpecEntity): DeviceSpecEntity =
        sanitizeDeviceSpec(spec)

    private fun mergeSpecs(base: DeviceSpecEntity?, incoming: DeviceSpecEntity?): DeviceSpecEntity? =
        mergeDeviceSpecs(base, incoming)

    suspend fun getOrFetchDeviceSpec(
        query: String,
        preferredDetailUrl: String? = null,
        forceRefresh: Boolean = false,
        resolvedBrandHint: String? = null,
        masterDisplayInches: Double? = null,
        strictSizeReject: Boolean = true
    ): DeviceSpecEntity? = withContext(Dispatchers.IO) {
        purgeLegacyOfflineSeedsOnce()
        val norm = SmartQueryEngine.normalizeQueryForAi(query)
        val cleanModel = norm.coreQuery.ifBlank { query.trim() }
        val baseKey = SmartQueryEngine.normalizeModelKeyForMatch(cleanModel)
        if (baseKey.length < 2) return@withContext null

        val targetYear = extractModelYear(query) ?: extractModelYear(cleanModel)
        val targetKey = buildGenerationCacheKey(query.ifBlank { cleanModel })
        val cleanBrandHint = resolvedBrandHint?.trim()?.takeIf { it.isNotBlank() }
        val normalizedPreferredUrl = preferredDetailUrl?.takeIf { it.isNotBlank() }?.let(::normalizeGsmUrl)

        fun DeviceSpecEntity.effectiveInchesValue(): Double =
            verifiedInches?.toDouble()?.takeIf { it > 3.0 } ?: displayInches.takeIf { it > 3.0 } ?: 0.0

        fun DeviceSpecEntity.matchesRequestedGenerationAndSize(): Boolean {
            if (targetYear != null) {
                val specYear = extractModelYear(model) ?: extractModelYear(launchDate.orEmpty())
                if (specYear != null && specYear != targetYear) return false
            }
            if (strictSizeReject && masterDisplayInches != null && masterDisplayInches > 4.0) {
                val candIn = effectiveInchesValue()
                if (candIn > 3.0 && abs(candIn - masterDisplayInches) >= EXTREME_DISPLAY_MISMATCH_INCHES) {
                    return false
                }
            }
            return true
        }

        // 0. Check 0ms in-memory LruCache & Room DeviceSpecDao first (generation + size aware)
        val memHit = if (!forceRefresh) {
            (specLruCache.get(targetKey) ?: if (targetKey == baseKey) null else specLruCache.get(baseKey))
                ?.let(::sanitizeCachedSpec)
                ?: cleanBrandHint?.let { hint ->
                    val hintedKey = buildGenerationCacheKey("$hint $cleanModel")
                    specLruCache.get(hintedKey)?.let(::sanitizeCachedSpec)
                }
        } else {
            null
        }
        if (memHit != null &&
            memHit.isCompleteSpec() &&
            memHit.matchesRequestedGenerationAndSize() &&
            SmartQueryEngine.matchesExactModelVariant(memHit.model, cleanModel, memHit.knownAsList())
        ) {
            prefetchImage(memHit.imageUrl)
            return@withContext memHit
        }

        val cached = (if (targetKey != baseKey) {
            dao.getByKey(targetKey)?.let(::sanitizeCachedSpec)
        } else {
            null
        } ?: findBestLocalSpec(cleanModel, baseKey)?.let(::sanitizeCachedSpec)
            ?: cleanBrandHint?.let { hint ->
                findBestLocalSpec("$hint $cleanModel")?.let(::sanitizeCachedSpec)
            })
            ?.takeIf { it.matchesRequestedGenerationAndSize() }
        if (cached != null &&
            !forceRefresh &&
            cached.isCompleteSpec() &&
            (normalizedPreferredUrl.isNullOrBlank() ||
                cached.gsmArenaUrl.isBlank() ||
                cached.gsmArenaUrl.equals(normalizedPreferredUrl, ignoreCase = true))
        ) {
            specLruCache.put(targetKey, cached)
            prefetchImage(cached.imageUrl)
            return@withContext cached
        }

        // Skip repeating HTTP fetches for keys that missed within the last 12 hours
        if (!forceRefresh) {
            val missedAt = negativeMissCache[targetKey]
            if (missedAt != null && (System.currentTimeMillis() - missedAt) < NEGATIVE_MISS_TTL_MS) {
                return@withContext cached
            }
            // Deduplicate concurrent in-flight fetches for the same generation-aware key
            inFlightFetches[targetKey]?.let { existingDeferred ->
                return@withContext existingDeferred.await()
            }
        }

        val deferred = CompletableDeferred<DeviceSpecEntity?>()
        if (!forceRefresh) {
            val prior = inFlightFetches.putIfAbsent(targetKey, deferred)
            if (prior != null) {
                return@withContext prior.await()
            }
        }

        try {
            val fetched = liveFetchSemaphore.withPermit {
                var accumulated: DeviceSpecEntity? = cached
                val gsmBlocked = AtomicBoolean(false)

                val normalizedCandidates = buildPhotoSearchCandidates(cleanModel)
                val primaryCandidate = normalizedCandidates.firstOrNull() ?: cleanModel
                // Keep year token on match target when user/result specifies a generation year (e.g. "(2021)")
                val matchTargetWithYear = if (targetYear != null && !primaryCandidate.contains(targetYear.toString())) {
                    "$primaryCandidate ($targetYear)"
                } else {
                    primaryCandidate
                }

                val cascadeQuery = if (extractBrandFromModel(primaryCandidate).isBlank() && !cleanBrandHint.isNullOrBlank()) {
                    "$cleanBrandHint $primaryCandidate"
                } else {
                    primaryCandidate
                }

                // SCRAPER 1: GSMArena (`res.php3?sSearch=`) — generation & display-size aware link selection
                for (cand in normalizedCandidates) {
                    if (gsmBlocked.get()) break
                    val candTarget = if (targetYear != null && !cand.contains(targetYear.toString())) {
                        "$cand ($targetYear)"
                    } else {
                        cand
                    }
                    val gsmHit = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                        fetchSpecFromGsmArenaSource(
                            cleanModel = cand,
                            preferredDetailUrl = if (cand == primaryCandidate) {
                                normalizedPreferredUrl?.takeIf { it.contains("gsmarena.com", ignoreCase = true) }
                            } else null,
                            cached = accumulated,
                            gsmBlocked = gsmBlocked,
                            resolvedBrandHint = cleanBrandHint,
                            targetQueryOverride = candTarget,
                            masterDisplayInches = masterDisplayInches
                        )
                    }
                    if (gsmHit != null && !gsmHit.matchesRequestedGenerationAndSize()) {
                        continue
                    }
                    accumulated = mergeSpecs(accumulated, gsmHit)
                    if (accumulated != null && isTrustedDeviceImageUrl(accumulated.imageUrl)) break
                }

                // SCRAPER 2: Smartprix Fallback — also generation & display-size aware
                if (accumulated == null || !accumulated.isCompleteSpec()) {
                    val smartprixCandidates = buildList {
                        accumulated?.model?.takeIf { it.isNotBlank() }?.let { add(it) }
                        add(cascadeQuery)
                        normalizedCandidates.forEach { if (!contains(it)) add(it) }
                    }.distinct().take(3)
                    for (cand in smartprixCandidates) {
                        val candTarget = if (targetYear != null && !cand.contains(targetYear.toString())) {
                            "$cand ($targetYear)"
                        } else {
                            cand
                        }
                        val smartprixHit = withTimeoutOrNull(6_000L) {
                            fetchSpecFromSmartprix(
                                query = cand,
                                targetQueryForMatch = candTarget,
                                partialSpec = accumulated,
                                resolvedBrandHint = cleanBrandHint,
                                masterDisplayInches = masterDisplayInches
                            )
                        }
                        if (smartprixHit != null &&
                            smartprixHit.matchesRequestedGenerationAndSize() &&
                            SmartQueryEngine.matchesExactModelVariant(
                                candidate = smartprixHit.model,
                                targetModel = cand,
                                knownAliases = smartprixHit.knownAsList()
                            )
                        ) {
                            accumulated = mergeSpecs(accumulated, smartprixHit)
                            if (isTrustedDeviceImageUrl(accumulated?.imageUrl)) break
                        }
                    }
                }

                // If a fetched spec conflicts wildly with Master Model diagonal (e.g. old 4.50" vs 6.58"),
                // retry with explicit modern year queries (2025 -> 2021) preferring the newest matching release.
                if (masterDisplayInches != null && masterDisplayInches > 4.0) {
                    val currentInches = accumulated?.effectiveInchesValue() ?: 0.0
                    val needsModernRetry = accumulated == null ||
                        (currentInches > 3.0 && abs(currentInches - masterDisplayInches) >= EXTREME_DISPLAY_MISMATCH_INCHES)
                    if (needsModernRetry) {
                        var retryHit: DeviceSpecEntity? = null
                        val yearsToTry = if (targetYear != null) listOf(targetYear) else listOf(2025, 2024, 2023, 2022, 2021)
                        for (yr in yearsToTry) {
                            if (gsmBlocked.get()) break
                            val yearQuery = "$primaryCandidate $yr"
                            val hit = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                                fetchSpecViaResPhp3(
                                    searchQuery = yearQuery,
                                    targetQueryForMatch = matchTargetWithYear,
                                    fallback = null,
                                    gsmBlocked = gsmBlocked,
                                    masterDisplayInches = masterDisplayInches
                                )
                            }
                            if (hit != null) {
                                val hitIn = hit.effectiveInchesValue()
                                if (hitIn > 3.0 && abs(hitIn - masterDisplayInches) < EXTREME_DISPLAY_MISMATCH_INCHES) {
                                    retryHit = hit
                                    break
                                }
                            }
                        }
                        if (retryHit != null) {
                            accumulated = retryHit
                        } else if (strictSizeReject && currentInches > 3.0 && abs(currentInches - masterDisplayInches) >= EXTREME_DISPLAY_MISMATCH_INCHES) {
                            // Never return or cache the wrong old generation's photo/specs
                            accumulated = null
                        }
                    }
                }

                // SCRAPER 3: DeviceSpecifications JSON + Spec Fallback
                if (accumulated == null || !accumulated.isCompleteSpec()) {
                    val deviceSpecsQuery = accumulated?.model?.takeIf { it.isNotBlank() } ?: cascadeQuery
                    val deviceSpecsHit = withTimeoutOrNull(6_000L) {
                        fetchSpecFromDeviceSpecifications(
                            query = deviceSpecsQuery,
                            partialSpec = accumulated,
                            preferredDetailUrl = normalizedPreferredUrl?.takeIf {
                                it.contains("devicespecifications.com", ignoreCase = true)
                            }
                        )
                    }
                    if (deviceSpecsHit != null &&
                        deviceSpecsHit.matchesRequestedGenerationAndSize() &&
                        SmartQueryEngine.matchesExactModelVariant(
                            candidate = deviceSpecsHit.model,
                            targetModel = primaryCandidate,
                            knownAliases = deviceSpecsHit.knownAsList()
                        )
                    ) {
                        accumulated = mergeSpecs(accumulated, deviceSpecsHit)
                    }
                }

                // Final safety gate: never return/persist a wildly conflicting old-generation spec
                if (accumulated != null && !accumulated.matchesRequestedGenerationAndSize()) {
                    null
                } else {
                    accumulated
                }
            }

            val resolved = fetched?.let(::sanitizeCachedSpec)
            val result = if (resolved != null) {
                negativeMissCache.remove(targetKey)
                val resolvedGenKey = buildGenerationCacheKey(
                    if (targetYear != null && extractModelYear(resolved.model) == null) {
                        "${resolved.model} ($targetYear)"
                    } else {
                        resolved.model
                    }
                )
                val keyedResolved = if (resolved.modelKey != resolvedGenKey) {
                    resolved.copy(modelKey = resolvedGenKey)
                } else {
                    resolved
                }
                val withHistoryVotes = if (cached != null && cached.modelKey == keyedResolved.modelKey) {
                    keyedResolved.copy(
                        fitYesCount = cached.fitYesCount,
                        fitNoCount = cached.fitNoCount,
                        excludedModelsJson = cached.excludedModelsJson
                    )
                } else {
                    keyedResolved
                }
                specLruCache.put(targetKey, withHistoryVotes)
                specLruCache.put(withHistoryVotes.modelKey, withHistoryVotes)
                dao.upsert(withHistoryVotes)
                if (isTrustedDeviceImageUrl(withHistoryVotes.imageUrl)) {
                    prefetchImage(withHistoryVotes.imageUrl)
                }
                withHistoryVotes
            } else {
                negativeMissCache[targetKey] = System.currentTimeMillis()
                cached?.also {
                    specLruCache.put(targetKey, it)
                    if (isTrustedDeviceImageUrl(it.imageUrl)) prefetchImage(it.imageUrl)
                }
            }
            deferred.complete(result)
            return@withContext result
        } catch (ce: CancellationException) {
            deferred.cancel(ce)
            throw ce
        } catch (t: Throwable) {
            deferred.complete(cached)
            return@withContext cached
        } finally {
            if (!forceRefresh) {
                inFlightFetches.remove(targetKey, deferred)
            }
        }
    }

    /**
     * Direct Kotlin Port of the GSMArena `res.php3` scraper:
     * 1. If a preferred GSMArena device URL is provided, scrapes it directly.
     * 2. Otherwise queries `https://www.gsmarena.com/res.php3?sSearch=<encoded>` with
     *    `followRedirects(true)` and `User-Agent: Mozilla/5.0`.
     *    - If redirected straight to a `-[0-9]+.php` device page, parses the HTML immediately
     *      without a second HTTP call.
     *    - Otherwise extracts links from `div.makers ul li a`, `a.lister-item[href*=.php]`, and
     *      `a.article-link[href*=.php]`, picks the exact variant match (e.g. `"vivo T5"` over
     *      `"vivo T5 Pro"` / `"vivo T5x"`), keeps its thumbnail as a backup image URL, and
     *      fetches the device spec page.
     * 3. Bare Model Brand Retry: if a bare model code like `"T5"` or `"Y04"` returns no direct hit
     *    and Meibo/NE-Minute resolved the brand (e.g. `"VIVO"`), automatically retries with
     *    `"VIVO T5"`.
     */
    private suspend fun fetchSpecFromGsmArenaSource(
        cleanModel: String,
        preferredDetailUrl: String?,
        cached: DeviceSpecEntity?,
        gsmBlocked: AtomicBoolean,
        resolvedBrandHint: String? = null,
        targetQueryOverride: String? = null,
        masterDisplayInches: Double? = null
    ): DeviceSpecEntity? {
        val directUrl = preferredDetailUrl
            ?: cached?.gsmArenaUrl?.takeIf { it.contains("gsmarena.com", ignoreCase = true) }?.let(::normalizeGsmUrl)
        if (!directUrl.isNullOrBlank()) {
            val scraped = scrapeDeviceSpecPage(directUrl, cached, gsmBlocked)
            if (scraped != null) return scraped
            if (gsmBlocked.get()) return null
        }

        val matchTarget = targetQueryOverride ?: cleanModel
        // Attempt 1: query res.php3?sSearch= with the searched model
        val primaryHit = fetchSpecViaResPhp3(
            searchQuery = cleanModel,
            targetQueryForMatch = matchTarget,
            fallback = cached,
            gsmBlocked = gsmBlocked,
            masterDisplayInches = masterDisplayInches
        )
        if (primaryHit != null || gsmBlocked.get()) {
            return primaryHit
        }

        // Attempt 2 (Bare Model Brand Retry): e.g. bare "T5" or "Y04" + resolved brand "VIVO" -> "VIVO T5"
        val hint = resolvedBrandHint?.trim().orEmpty()
        if (hint.isNotBlank() && extractBrandFromModel(cleanModel).isBlank()) {
            val brandedQuery = "$hint $cleanModel".trim()
            if (!brandedQuery.equals(cleanModel, ignoreCase = true)) {
                Log.d(GSM_TAG, "Bare model '$cleanModel' missed on res.php3; retrying with brand hint '$brandedQuery'")
                return fetchSpecViaResPhp3(
                    searchQuery = brandedQuery,
                    targetQueryForMatch = brandedQuery,
                    fallback = cached,
                    gsmBlocked = gsmBlocked,
                    masterDisplayInches = masterDisplayInches
                )
            }
        }
        return null
    }

    private fun fetchSpecViaResPhp3(
        searchQuery: String,
        targetQueryForMatch: String,
        fallback: DeviceSpecEntity?,
        gsmBlocked: AtomicBoolean,
        masterDisplayInches: Double? = null
    ): DeviceSpecEntity? {
        if (gsmBlocked.get()) return null
        val encoded = URLEncoder.encode(searchQuery.trim(), "UTF-8")
        val searchUrl = "${GSM_BASE_URL}res.php3?sSearch=$encoded"

        return try {
            val req = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", GSM_BASE_URL)
                .build()

            var selectedLink: GsmSearchResultLink? = null
            var directParsedSpec: DeviceSpecEntity? = null

            gsmDetailClient.newCall(req).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) {
                    gsmBlocked.set(true)
                    Log.w(GSM_TAG, "GSMArena HTTP ${resp.code} on $searchUrl")
                    return null
                }
                if (!resp.isSuccessful) {
                    Log.d(GSM_TAG, "GSMArena res.php3 HTTP ${resp.code} for '$searchQuery'")
                    return null
                }
                val effectiveUrl = normalizeGsmUrl(resp.request.url.toString())
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null

                // Step 1A: Direct Redirect Handling (res.php3 redirected straight to ...-12345.php)
                if (isDirectGsmDeviceUrl(effectiveUrl)) {
                    val parsed = parseGsmDeviceSpecHtml(
                        html = html,
                        detailUrl = effectiveUrl,
                        backupThumbnailUrl = null,
                        fallback = fallback
                    )
                    if (parsed != null &&
                        SmartQueryEngine.matchesExactModelVariant(
                            candidate = parsed.model,
                            targetModel = targetQueryForMatch,
                            knownAliases = parsed.knownAsList()
                        )
                    ) {
                        directParsedSpec = parsed
                    }
                    return@use
                }

                // Step 1B: Search Results Link Selection across all 3 GSMArena selectors
                val links = extractSearchResultLinks(html)
                selectedLink = pickExactVariantSearchLink(
                    query = targetQueryForMatch,
                    links = links,
                    masterDisplayInches = masterDisplayInches
                )
            }

            if (directParsedSpec != null) {
                return directParsedSpec
            }

            val chosen = selectedLink ?: return null
            val scraped = scrapeDeviceSpecPage(
                detailUrl = chosen.url,
                fallback = fallback,
                gsmBlocked = gsmBlocked,
                backupThumbnailUrl = chosen.thumbnailUrl
            )
            if (scraped != null) return scraped

            // If step 2 failed transiently but we already have the exact title + thumbnail from search results
            val safeThumb = normalizeTrustedImageUrl(chosen.thumbnailUrl, GSM_BASE_URL)
            if (safeThumb.isNotBlank()) {
                val key = buildGenerationCacheKey(chosen.title)
                DeviceSpecEntity(
                    modelKey = key,
                    model = chosen.title,
                    brand = extractBrandFromModel(chosen.title),
                    deviceType = DeviceSpecEntity.inferDeviceType(chosen.title, chosen.displayInches),
                    displayInches = chosen.displayInches,
                    cutoutType = "",
                    imageUrl = safeThumb,
                    gsmArenaUrl = chosen.url,
                    lastUpdated = System.currentTimeMillis(),
                    isOfflineSeed = false
                )
            } else {
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "GSMArena res.php3 fetch failed ($searchQuery): ${t.message}")
            null
        }
    }

    /**
     * Scraper 2: Smartprix Mobile Fallback (`https://www.smartprix.com/mobiles/?q=...`).
     * Fetches the Smartprix search results page with mobile Chrome UA & Smartprix Referer,
     * selects ONLY the exact model variant product card (`div.sm-product a.name, a[href*="/mobiles/"][href*="-ppd"]`),
     * parses thumbnail + display summary (`6.76 inches, ... Display with Punch Hole` / `Water Drop Notch`),
     * and scrapes the product detail page (`Full Specs` table) for `Dimensions` (`Height × Width mm`)
     * and `Curved` vs `Flat` display notes.
     */
    private suspend fun fetchSpecFromSmartprix(
        query: String,
        targetQueryForMatch: String,
        partialSpec: DeviceSpecEntity?,
        resolvedBrandHint: String? = null,
        masterDisplayInches: Double? = null
    ): DeviceSpecEntity? {
        val primary = querySmartprixOnce(query, targetQueryForMatch, partialSpec, masterDisplayInches)
        if (primary != null) return primary

        val hint = resolvedBrandHint?.trim().orEmpty()
        if (hint.isNotBlank() && extractBrandFromModel(query).isBlank()) {
            val branded = "$hint $query".trim()
            if (!branded.equals(query, ignoreCase = true)) {
                return querySmartprixOnce(branded, branded, partialSpec, masterDisplayInches)
            }
        }
        return null
    }

    private suspend fun querySmartprixOnce(
        searchQuery: String,
        targetQueryForMatch: String,
        partialSpec: DeviceSpecEntity?,
        masterDisplayInches: Double? = null
    ): DeviceSpecEntity? {
        val encoded = URLEncoder.encode(searchQuery.trim(), "UTF-8")
        val searchUrl = "${SMARTPRIX_BASE_URL}mobiles/?q=$encoded"
        currentCoroutineContext().ensureActive()

        val searchHtml = fetchHtmlString(
            url = searchUrl,
            userAgent = SMARTPRIX_USER_AGENT,
            referer = SMARTPRIX_BASE_URL
        ) ?: return null

        val cards = extractSmartprixSearchCards(searchHtml)
        val chosen = pickExactSmartprixCard(
            query = targetQueryForMatch,
            cards = cards,
            masterDisplayInches = masterDisplayInches
        ) ?: return null

        // Parse summary specs immediately from search card so we still return photo + inches/cutout
        // even if the product detail request times out
        val summarySpec = parseSmartprixCardSummary(chosen, partialSpec)

        currentCoroutineContext().ensureActive()
        val detailHtml = fetchHtmlString(
            url = chosen.url,
            userAgent = SMARTPRIX_USER_AGENT,
            referer = searchUrl
        )
        if (detailHtml.isNullOrBlank()) {
            return summarySpec
        }
        return parseSmartprixDetailHtml(
            html = detailHtml,
            card = chosen,
            fallback = summarySpec ?: partialSpec
        ) ?: summarySpec
    }

    private fun fetchHtmlString(
        url: String,
        userAgent: String,
        referer: String
    ): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", referer)
                .build()
            gsmDetailClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.d(GSM_TAG, "Scraper HTTP ${resp.code} on $url")
                    return null
                }
                resp.body?.string()?.takeIf { it.isNotBlank() }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "HTML fetch skipped ($url): ${t.message}")
            null
        }
    }

    /**
     * Scraper 3: DeviceSpecifications.com JSON Search API (`index.php?sLanguage=en&action=search&search=...`)
     * with HTML listing fallback. Parses exact model, brand, URL, and `/images/model/` photo.
     */
    private suspend fun searchDeviceSpecificationsCards(query: String, limit: Int): List<AutocompletePhoneItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val jsonSearchUrl = "${DEVICESPECS_BASE_URL}index.php?sLanguage=en&action=search&search=$encoded"
        currentCoroutineContext().ensureActive()
        val jsonHits = fetchDeviceSpecificationsJsonCards(jsonSearchUrl, limit)
        if (jsonHits.isNotEmpty()) return jsonHits

        val finderUrl = "${DEVICESPECS_BASE_URL}en/model-finder?search=$encoded"
        val doc = fetchHtmlDocument(finderUrl, referer = DEVICESPECS_BASE_URL) ?: return emptyList()
        return parseDeviceSpecificationsList(doc, limit)
    }

    private fun fetchDeviceSpecificationsJsonCards(url: String, limit: Int): List<AutocompletePhoneItem> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("User-Agent", SMARTPRIX_USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", DEVICESPECS_BASE_URL)
                .build()

            gsmSearchClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty().trim()
                if (body.isBlank()) return emptyList()

                if (body.startsWith("<")) {
                    val doc = Jsoup.parse(body, DEVICESPECS_BASE_URL)
                    return parseDeviceSpecificationsList(doc, limit)
                }

                val parsed = JSONTokener(body).nextValue()
                val arr: JSONArray = when (parsed) {
                    is JSONArray -> parsed
                    is JSONObject -> parsed.optJSONArray("results")
                        ?: parsed.optJSONArray("items")
                        ?: parsed.optJSONArray("data")
                        ?: parsed.optJSONArray("models")
                        ?: return emptyList()
                    else -> return emptyList()
                }

                val items = ArrayList<AutocompletePhoneItem>(minOf(arr.length(), limit))
                val seen = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawBrand = obj.optString("brand", "").trim()
                    val rawModel = obj.optString("model", "")
                        .ifBlank { obj.optString("name", "") }
                        .ifBlank { obj.optString("title", "") }
                        .trim()
                    if (rawModel.isBlank()) continue

                    val fullTitle = if (rawBrand.isNotBlank() &&
                        !rawModel.startsWith(rawBrand, ignoreCase = true)
                    ) {
                        "$rawBrand $rawModel"
                    } else {
                        rawModel
                    }.replace(MULTI_WHITESPACE_REGEX, " ").trim()

                    val key = SmartQueryEngine.normalizeModelKeyForMatch(fullTitle)
                    if (key.length < 2 || !seen.add(key)) continue

                    val rawUrl = obj.optString("url", "")
                        .ifBlank { obj.optString("link", "") }
                        .trim()
                    val detailUrl = normalizeAbsoluteUrl(rawUrl, DEVICESPECS_BASE_URL)

                    val rawImg = obj.optString("image", "")
                        .ifBlank { obj.optString("img", "") }
                        .ifBlank { obj.optString("photo", "") }
                        .trim()
                    val imgUrl = normalizeTrustedImageUrl(rawImg, DEVICESPECS_BASE_URL)

                    val devType = DeviceSpecEntity.inferDeviceType(fullTitle)
                    items.add(
                        AutocompletePhoneItem(
                            modelKey = key,
                            model = fullTitle,
                            brand = rawBrand.ifBlank { extractBrandFromModel(fullTitle) },
                            imageUrl = imgUrl,
                            gsmArenaUrl = detailUrl,
                            deviceType = devType,
                            isCached = false
                        )
                    )
                    if (items.size >= limit) break
                }
                items
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "DeviceSpecifications JSON search skipped: ${t.message}")
            emptyList()
        }
    }

    private fun parseDeviceSpecificationsList(doc: Document, limit: Int): List<AutocompletePhoneItem> {
        val items = ArrayList<AutocompletePhoneItem>(limit)
        val seen = HashSet<String>()
        val links = doc.select("div.model-listing-container-80 a[href*=/en/model/], a[href*=/en/model/]")
        for (a in links) {
            val href = a.attr("href").trim()
            if (href.isBlank() || !href.contains("/en/model/")) continue
            val detailUrl = normalizeAbsoluteUrl(href, DEVICESPECS_BASE_URL)

            val cardEl = a.closest("div.model-listing-container-80 > div") ?: a.parent() ?: a
            val title = a.selectFirst("h3, h4, span")?.text()?.trim()
                ?.ifBlank { a.text().trim() }
                ?.ifBlank { cardEl.selectFirst("h3, h4")?.text()?.trim().orEmpty() }
                .orEmpty()
                .replace(MULTI_WHITESPACE_REGEX, " ")
            if (title.length < 2) continue

            val key = SmartQueryEngine.normalizeModelKeyForMatch(title)
            if (key.length < 2 || !seen.add(key)) continue

            val imgEl = cardEl.selectFirst("img[src*=/images/model/], img[data-src*=/images/model/], img")
            val rawImg = imgEl?.absUrl("src")?.trim().orEmpty()
                .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
                .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
                .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
            val imgUrl = normalizeTrustedImageUrl(rawImg, DEVICESPECS_BASE_URL)

            val briefText = cardEl.select(".model-brief-facts").text().ifBlank { cardEl.text() }
            val inches = DISPLAY_INCHES_REGEX.find(briefText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
            val (hMm, wMm) = extractNormalizedBodyDimensions(briefText, isTablet = inches >= 7.8)
            val panel = extractDisplayPanel(briefText)
            val verifiedCurved = extractVerifiedCurvature(briefText, title, panel)

            val devType = DeviceSpecEntity.inferDeviceType(title, inches)
            val cachedSpec = DeviceSpecEntity(
                modelKey = key,
                model = title,
                brand = extractBrandFromModel(title),
                deviceType = devType,
                heightMm = hMm,
                widthMm = wMm,
                displayInches = inches,
                isCurved = verifiedCurved == true,
                cutoutType = "",
                imageUrl = imgUrl,
                gsmArenaUrl = "",
                verifiedInches = inches.takeIf { it > 4.0 }?.toFloat(),
                verifiedIsCurved = verifiedCurved,
                displayPanel = panel,
                verifiedHeightMm = hMm.takeIf { it > 0.0 }?.toFloat(),
                verifiedWidthMm = wMm.takeIf { it > 0.0 }?.toFloat()
            )
            items.add(
                AutocompletePhoneItem(
                    modelKey = key,
                    model = title,
                    brand = cachedSpec.brand,
                    imageUrl = imgUrl,
                    gsmArenaUrl = detailUrl,
                    deviceType = devType,
                    displayInches = inches,
                    heightMm = hMm,
                    widthMm = wMm,
                    specSnippet = cachedSpec.formattedDimensionsBadge(),
                    isCached = false,
                    cachedSpec = if (hMm > 0.0 && wMm > 0.0) cachedSpec else null
                )
            )
            if (items.size >= limit) break
        }
        return items
    }

    private suspend fun fetchSpecFromDeviceSpecifications(
        query: String,
        partialSpec: DeviceSpecEntity?,
        preferredDetailUrl: String? = null
    ): DeviceSpecEntity? {
        val candidates = if (preferredDetailUrl.isNullOrBlank()) {
            searchDeviceSpecificationsCards(query, limit = 10)
        } else {
            emptyList()
        }
        val best = selectBestMatchingAutocompleteItem(query, candidates)
        val detailUrl = preferredDetailUrl
            ?: best?.gsmArenaUrl?.takeIf { it.contains("devicespecifications.com", ignoreCase = true) }

        val doc = detailUrl?.let { fetchHtmlDocument(it, referer = DEVICESPECS_BASE_URL) }
        if (doc == null) {
            return best?.let {
                DeviceSpecEntity(
                    modelKey = it.modelKey,
                    model = it.model,
                    brand = it.brand,
                    deviceType = it.deviceType,
                    heightMm = it.heightMm,
                    widthMm = it.widthMm,
                    displayInches = it.displayInches,
                    cutoutType = "",
                    imageUrl = normalizeTrustedImageUrl(it.imageUrl, DEVICESPECS_BASE_URL),
                    verifiedInches = it.displayInches.takeIf { d -> d > 4.0 }?.toFloat(),
                    verifiedHeightMm = it.heightMm.takeIf { h -> h > 0.0 }?.toFloat(),
                    verifiedWidthMm = it.widthMm.takeIf { w -> w > 0.0 }?.toFloat()
                )
            }
        }

        return parseDeviceSpecificationsDetailDocument(
            doc = doc,
            best = best,
            partialSpec = partialSpec
        )
    }

    /**
     * Source 3: Wikipedia / Wikimedia Official Free JSON API (`en.wikipedia.org/w/api.php`) — zero bot blocks.
     * Extracts official `thumbnail.source` validated strictly via [isTrustedDeviceImageUrl].
     */
    private fun fetchSpecFromWikipedia(query: String): DeviceSpecEntity? {
        return try {
            val encoded = URLEncoder.encode("$query smartphone", "UTF-8")
            val apiUrl =
                "$WIKIMEDIA_API_URL?action=query&generator=search&gsrsearch=$encoded&gsrlimit=2" +
                    "&prop=pageimages|extracts&piprop=thumbnail&pithumbsize=400&exintro=1&explaintext=1&format=json"
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/json")
                .header("User-Agent", WIKIMEDIA_USER_AGENT)
                .build()

            gsmDetailClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null

                val pagesObj = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return null
                val keys = pagesObj.keys()
                var bestTitle = ""
                var bestThumb = ""
                var bestInches = 0.0
                var bestCurved: Boolean? = null
                var bestScore = 0.0

                while (keys.hasNext()) {
                    val page = pagesObj.optJSONObject(keys.next()) ?: continue
                    val title = page.optString("title", "").trim()
                    if (title.isBlank()) continue
                    if (SmartQueryEngine.hasTierOrScreenConflict(query, title)) continue

                    val score = SmartQueryEngine.fuzzyScore(query, title)
                    val thumb = normalizeTrustedImageUrl(
                        page.optJSONObject("thumbnail")?.optString("source", "").orEmpty(),
                        "https://upload.wikimedia.org/"
                    )
                    val extract = page.optString("extract", "")
                    val inches = WIKI_INCH_REGEX.find(extract)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                        ?: DISPLAY_INCHES_REGEX.find(extract)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                        ?: 0.0
                    val panel = extractDisplayPanel(extract)
                    val verifiedCurved = extractVerifiedCurvature(extract, title, panel)

                    val effectiveScore = score + (if (thumb.isNotBlank()) 0.10 else 0.0)
                    if (score >= 0.42 && effectiveScore > bestScore) {
                        bestScore = effectiveScore
                        bestTitle = title
                        bestThumb = thumb
                        bestInches = inches
                        bestCurved = verifiedCurved
                    }
                }

                if (bestTitle.isBlank() || (bestThumb.isBlank() && bestInches <= 4.0)) return null
                val modelKey = SmartQueryEngine.normalizeModelKeyForMatch(bestTitle)
                DeviceSpecEntity(
                    modelKey = modelKey,
                    model = bestTitle,
                    brand = extractBrandFromModel(bestTitle),
                    deviceType = DeviceSpecEntity.inferDeviceType(bestTitle, bestInches),
                    displayInches = bestInches,
                    isCurved = bestCurved == true,
                    cutoutType = "",
                    imageUrl = bestThumb,
                    lastUpdated = System.currentTimeMillis(),
                    isOfflineSeed = false,
                    verifiedInches = bestInches.takeIf { it > 4.0 }?.toFloat(),
                    verifiedIsCurved = bestCurved
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "Wikipedia cascade lookup skipped ($query): ${t.message}")
            null
        }
    }

    private fun extractDisplayPanel(text: String): String? =
        extractDisplayPanelFromText(text)

    private fun extractVerifiedCurvature(text: String, title: String, panel: String?): Boolean? =
        extractVerifiedCurvatureFromDisplayType(text)

    private fun extractVerifiedCutoutType(text: String, title: String, resolvedType: String): String? = when {
        resolvedType == DeviceSpecEntity.DEVICE_TYPE_TABLET &&
            !title.contains("ultra", ignoreCase = true) -> "bezel"
        title.contains("iphone 14 pro", ignoreCase = true) ||
            title.contains("iphone 15", ignoreCase = true) ||
            title.contains("iphone 16", ignoreCase = true) ||
            PILL_SPEC_REGEX.containsMatchIn(text) -> "pill"
        title.contains("iphone 12", ignoreCase = true) ||
            title.contains("iphone 13", ignoreCase = true) ||
            title.contains("iphone 14", ignoreCase = true) ||
            NOTCH_SPEC_REGEX.containsMatchIn(text) -> "notch"
        WATERDROP_SPEC_REGEX.containsMatchIn(text) -> "waterdrop"
        PUNCH_EXPLICIT_REGEX.containsMatchIn(text) -> "punch"
        else -> null
    }

    private fun fetchHtmlDocument(url: String, referer: String): Document? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", referer)
                .build()
            gsmDetailClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null
                val finalUrl = normalizeAbsoluteUrl(resp.request.url.toString(), referer)
                Jsoup.parse(html, finalUrl.ifBlank { referer })
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "HTML fetch skipped ($url): ${t.message}")
            null
        }
    }

    private fun extractNormalizedBodyDimensions(text: String, isTablet: Boolean): Pair<Double, Double> =
        extractBodyDimensionsMm(text, isTablet)

    suspend fun findBestLocalSpec(query: String, precomputedKey: String? = null): DeviceSpecEntity? =
        withContext(Dispatchers.IO) {
            purgeLegacyOfflineSeedsOnce()
            val key = precomputedKey ?: SmartQueryEngine.normalizeModelKeyForMatch(query)
            if (key.length < 2) return@withContext null
            specLruCache.get(key)?.takeIf {
                SmartQueryEngine.matchesExactModelVariant(it.model, query, it.knownAsList())
            }?.let { return@withContext it }

            dao.getByKey(key)?.takeIf {
                SmartQueryEngine.matchesExactModelVariant(it.model, query, it.knownAsList())
            }?.let {
                specLruCache.put(key, it)
                return@withContext it
            }

            val candidates = dao.searchDevices(query = query.trim(), compactKey = key, limit = 15)
            if (candidates.isEmpty()) return@withContext null

            candidates.firstOrNull { cand ->
                SmartQueryEngine.matchesExactModelVariant(cand.model, query, cand.knownAsList())
            }?.also { specLruCache.put(key, it) }
        }

    /**
     * Hydrates a batch of model names in ONE SQLite query (`getSpecsByKeys`) plus 0ms LRU hits.
     * Keys are normalized via [DisplayComboEngine.normalizeModelKey] in the returned map.
     */
    suspend fun getLocalSpecsBatch(modelNames: List<String>): Map<String, DeviceSpecEntity> =
        withContext(Dispatchers.IO) {
            purgeLegacyOfflineSeedsOnce()
            if (modelNames.isEmpty()) return@withContext emptyMap()

            val displayKeyByMatchKey = LinkedHashMap<String, String>()
            val result = LinkedHashMap<String, DeviceSpecEntity>()
            val missingMatchKeys = mutableListOf<String>()

            for (raw in modelNames) {
                val displayKey = DisplayComboEngine.normalizeModelKey(raw)
                val matchKey = SmartQueryEngine.normalizeModelKeyForMatch(raw)
                if (matchKey.length < 2) continue
                displayKeyByMatchKey[matchKey] = displayKey
                val lru = specLruCache.get(matchKey)?.let(::sanitizeCachedSpec)
                if (lru != null) {
                    result[displayKey] = lru
                } else {
                    missingMatchKeys.add(matchKey)
                    val plusFallback = buildPhotoSearchCandidates(raw).firstOrNull()
                    if (plusFallback != null) {
                        val altKey = SmartQueryEngine.normalizeModelKeyForMatch(plusFallback)
                        if (altKey != matchKey && altKey.length >= 2) {
                            displayKeyByMatchKey.putIfAbsent(altKey, displayKey)
                            missingMatchKeys.add(altKey)
                        }
                    }
                }
            }

            if (missingMatchKeys.isNotEmpty()) {
                val rows = runCatching { dao.getSpecsByKeys(missingMatchKeys.distinct()) }.getOrDefault(emptyList())
                for (row in rows) {
                    val sanitized = sanitizeCachedSpec(row)
                    specLruCache.put(sanitized.modelKey, sanitized)
                    val mappedDisplayKey = displayKeyByMatchKey[sanitized.modelKey]
                        ?: DisplayComboEngine.normalizeModelKey(sanitized.model)
                    if (!result.containsKey(mappedDisplayKey)) {
                        result[mappedDisplayKey] = sanitized
                    }
                }
            }
            result
        }

    private fun selectBestMatchingAutocompleteItem(
        query: String,
        hits: List<AutocompletePhoneItem>
    ): AutocompletePhoneItem? {
        if (hits.isEmpty()) return null
        val exactHits = hits.filter { hit ->
            SmartQueryEngine.matchesExactModelVariant(hit.model, query)
        }
        if (exactHits.isEmpty()) return null
        val targetCanonical = SmartQueryEngine.canonicalVariantKey(query)
        return exactHits.sortedWith(
            compareByDescending<AutocompletePhoneItem> {
                if (SmartQueryEngine.canonicalVariantKey(it.model) == targetCanonical) 1 else 0
            }
                .thenBy { it.model.length }
                .thenByDescending { if (it.imageUrl.isNotBlank()) 1 else 0 }
        ).firstOrNull()
    }

    private fun scrapeDeviceSpecPage(
        detailUrl: String,
        fallback: DeviceSpecEntity?,
        gsmBlocked: AtomicBoolean? = null,
        backupThumbnailUrl: String? = null
    ): DeviceSpecEntity? {
        if (gsmBlocked?.get() == true) return null
        return try {
            val normalizedUrl = normalizeGsmUrl(detailUrl)
            val req = Request.Builder()
                .url(normalizedUrl)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", GSM_BASE_URL)
                .build()

            gsmDetailClient.newCall(req).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) {
                    gsmBlocked?.set(true)
                    Log.w(GSM_TAG, "GSMArena HTTP ${resp.code} on $normalizedUrl")
                    return null
                }
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null

                val finalUrl = normalizeGsmUrl(resp.request.url.toString()).ifBlank { normalizedUrl }
                val doc = Jsoup.parse(html, finalUrl)
                parseDeviceSpecDocument(doc, finalUrl, fallback, backupThumbnailUrl)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "GSMArena detail scrape skipped ($detailUrl): ${t.message}")
            null
        }
    }

    private fun parseDeviceSpecDocument(
        doc: Document,
        detailUrl: String,
        fallback: DeviceSpecEntity?,
        backupThumbnailUrl: String? = null
    ): DeviceSpecEntity? = parseGsmDeviceSpecDocument(
        doc = doc,
        detailUrl = detailUrl,
        backupThumbnailUrl = backupThumbnailUrl,
        fallback = fallback
    )

    /**
     * Strict Physical Dimension & Screen Profile Lock:
     * Requires same deviceType (Phone vs Tablet), exact same isCurved (Flat vs Curved),
     * exact same cutoutType, display size within ±0.03", and body dimensions within
     * ±0.20mm H × ±0.15mm W (tablets allow ±0.60mm / ±0.50mm tolerance).
     */
    fun isPhysicallyCompatible(hero: DeviceSpecEntity, candidate: DeviceSpecEntity): Boolean {
        if (hero.isTablet() != candidate.isTablet()) return false
        if (hero.isCurved != candidate.isCurved) return false
        val heroCutout = hero.cutoutType.trim().lowercase(Locale.ROOT).ifBlank { if (hero.isTablet()) "bezel" else "punch" }
        val candCutout = candidate.cutoutType.trim().lowercase(Locale.ROOT).ifBlank { if (candidate.isTablet()) "bezel" else "punch" }
        if (heroCutout != candCutout) return false

        val inchTol = if (hero.isTablet()) 0.12 else DISPLAY_INCHES_TOLERANCE
        if (hero.displayInches > 4.0 && candidate.displayInches > 4.0) {
            if (abs(hero.displayInches - candidate.displayInches) > inchTol) {
                return false
            }
        }
        val hTol = if (hero.isTablet()) 0.60 else HEIGHT_TOLERANCE_MM
        val wTol = if (hero.isTablet()) 0.50 else WIDTH_TOLERANCE_MM
        if (hero.hasValidDimensions() && candidate.hasValidDimensions()) {
            if (abs(hero.heightMm - candidate.heightMm) > hTol ||
                abs(hero.widthMm - candidate.widthMm) > wTol
            ) {
                return false
            }
        }
        return true
    }

    suspend fun isModelPhysicallyCompatibleWithHero(
        hero: DeviceSpecEntity,
        candidateModel: String,
        allowSameDisplayFactoryMold: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val candSpec = findBestLocalSpec(candidateModel) ?: return@withContext true
        if (candSpec.modelKey == hero.modelKey) return@withContext true
        if (isPhysicallyCompatible(hero, candSpec)) return@withContext true

        if (allowSameDisplayFactoryMold &&
            hero.isTablet() == candSpec.isTablet() &&
            hero.isCurved == candSpec.isCurved &&
            hero.cutoutType.equals(candSpec.cutoutType, ignoreCase = true) &&
            hero.displayInches > 4.0 &&
            candSpec.displayInches > 4.0 &&
            abs(hero.displayInches - candSpec.displayInches) <= (if (hero.isTablet()) 0.12 else DISPLAY_INCHES_TOLERANCE) &&
            abs(hero.heightMm - candSpec.heightMm) <= (if (hero.isTablet()) 1.2 else 0.60) &&
            abs(hero.widthMm - candSpec.widthMm) <= (if (hero.isTablet()) 1.0 else 0.60)
        ) {
            return@withContext true
        }
        false
    }

    /**
     * Combines live GSMArena "Known as" / "Versions" rebrands + strict Room dimension matches
     * (±0.20mm height, ±0.15mm width, matching flat/curved profile & cutout) from user-cached specs.
     */
    suspend fun findCompatibleSpecs(spec: DeviceSpecEntity): List<DeviceSpecEntity> = withContext(Dispatchers.IO) {
        purgeLegacyOfflineSeedsOnce()
        val results = LinkedHashMap<String, DeviceSpecEntity>()

        for (alias in spec.knownAsList()) {
            val aliasKey = SmartQueryEngine.normalizeModelKeyForMatch(alias)
            if (aliasKey.isEmpty() || aliasKey == spec.modelKey) continue
            val existing = dao.getByKey(aliasKey) ?: findBestLocalSpec(alias, aliasKey)
            if (existing != null && existing.modelKey != spec.modelKey) {
                val inchTol = if (spec.isTablet()) 0.15 else DISPLAY_INCHES_TOLERANCE
                val compatibleRebrand = existing.isTablet() == spec.isTablet() &&
                    existing.isCurved == spec.isCurved &&
                    existing.cutoutType.equals(spec.cutoutType, ignoreCase = true) &&
                    (spec.displayInches <= 4.0 || existing.displayInches <= 4.0 ||
                        abs(spec.displayInches - existing.displayInches) <= inchTol)
                if (compatibleRebrand) {
                    results.putIfAbsent(existing.modelKey, existing)
                }
            } else {
                results.putIfAbsent(
                    aliasKey,
                    DeviceSpecEntity(
                        modelKey = aliasKey,
                        model = alias,
                        brand = extractBrandFromModel(alias),
                        deviceType = spec.formattedDeviceTypeLabel(),
                        heightMm = spec.heightMm,
                        widthMm = spec.widthMm,
                        screenAreaCm2 = spec.screenAreaCm2,
                        bodyToScreenPct = spec.bodyToScreenPct,
                        displayInches = spec.displayInches,
                        isCurved = spec.isCurved,
                        cutoutType = spec.cutoutType,
                        imageUrl = ""
                    )
                )
            }
        }

        if (spec.hasValidDimensions()) {
            val hTol = if (spec.isTablet()) 0.60 else HEIGHT_TOLERANCE_MM
            val wTol = if (spec.isTablet()) 0.50 else WIDTH_TOLERANCE_MM
            val dimMatches = dao.findDimensionMatches(
                targetHeight = spec.heightMm,
                targetWidth = spec.widthMm,
                minHeight = spec.heightMm - hTol,
                maxHeight = spec.heightMm + hTol,
                minWidth = spec.widthMm - wTol,
                maxWidth = spec.widthMm + wTol,
                isCurved = spec.isCurved,
                cutoutType = spec.cutoutType,
                deviceType = spec.formattedDeviceTypeLabel(),
                excludeKey = spec.modelKey,
                limit = 20
            )
            for (cand in dimMatches) {
                if (isPhysicallyCompatible(spec, cand)) {
                    results.putIfAbsent(cand.modelKey, cand)
                }
            }
        }

        results.values.toList()
    }

    suspend fun lookupCachedThumbnail(modelName: String): String = withContext(Dispatchers.IO) {
        findBestLocalSpec(modelName)?.imageUrl.orEmpty()
    }

    suspend fun resolveMissingThumbnails(
        modelNames: List<String>,
        onThumbnailResolved: (modelKey: String, imageUrl: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val targets = modelNames.take(10)
        for (name in targets) {
            currentCoroutineContext().ensureActive()
            val key = SmartQueryEngine.normalizeModelKeyForMatch(name)
            if (key.length < 2) continue
            val local = findBestLocalSpec(name, key)
            if (local != null && local.imageUrl.isNotBlank()) {
                prefetchImage(local.imageUrl)
                onThumbnailResolved(key, local.imageUrl)
                continue
            }
            val liveHits = searchLiveAutocomplete(name, limit = 3)
            val best = liveHits.firstOrNull { it.modelKey == key }
                ?: liveHits.firstOrNull { SmartQueryEngine.fuzzyScore(name, it.model) >= 0.72 }
            if (best != null && best.imageUrl.isNotBlank()) {
                prefetchImage(best.imageUrl)
                if (local != null) {
                    dao.updateImageUrl(local.modelKey, best.imageUrl)
                } else {
                    dao.insertAllIgnore(
                        listOf(
                            DeviceSpecEntity(
                                modelKey = key,
                                model = name,
                                brand = extractBrandFromModel(name),
                                deviceType = best.deviceType,
                                imageUrl = best.imageUrl,
                                gsmArenaUrl = best.gsmArenaUrl,
                                isOfflineSeed = false
                            )
                        )
                    )
                }
                onThumbnailResolved(key, best.imageUrl)
            }
            delay(180L)
        }
    }

    fun prefetchImage(url: String) {
        val normalized = normalizeGsmUrl(url)
        if (normalized.isBlank()) return
        try {
            val req = ImageRequest.Builder(appContext)
                .data(normalized)
                .addHeader("User-Agent", userAgentForImageUrl(normalized))
                .addHeader("Referer", refererForImageUrl(normalized))
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build()
            appContext.imageLoader.enqueue(req)
        } catch (_: Throwable) {
        }
    }

    suspend fun recordFitYes(spec: DeviceSpecEntity) = withContext(Dispatchers.IO) {
        ensureRowExists(spec)
        dao.incrementFitYes(spec.modelKey)
    }

    suspend fun recordFitNo(spec: DeviceSpecEntity) = withContext(Dispatchers.IO) {
        ensureRowExists(spec)
        dao.incrementFitNo(spec.modelKey)
    }

    suspend fun excludeSiblingModel(heroSpec: DeviceSpecEntity, siblingModel: String): Set<String> =
        withContext(Dispatchers.IO) {
            ensureRowExists(heroSpec)
            val current = dao.getByKey(heroSpec.modelKey) ?: heroSpec
            val updatedList = current.excludedModelKeys().toMutableSet()
            val keyToRemove = SmartQueryEngine.normalizeModelKeyForMatch(siblingModel)
            if (keyToRemove.isNotEmpty()) {
                updatedList.add(keyToRemove)
                dao.updateExcludedModels(
                    modelKey = heroSpec.modelKey,
                    excludedJson = DeviceSpecEntity.encodeStringListJson(updatedList)
                )
            }
            updatedList
        }

    suspend fun restoreExcludedModels(heroSpec: DeviceSpecEntity) = withContext(Dispatchers.IO) {
        ensureRowExists(heroSpec)
        dao.updateExcludedModels(heroSpec.modelKey, "[]")
    }

    private suspend fun ensureRowExists(spec: DeviceSpecEntity) {
        if (dao.getByKey(spec.modelKey) == null) {
            dao.upsert(spec)
        }
    }

    /**
     * Refreshes specs and thumbnails strictly for devices the user has previously searched/cached.
     */
    suspend fun refreshCachedDeviceSpecs() = coroutineScope {
        if (_syncProgress.value.isRunning) return@coroutineScope
        syncJob?.cancel()
        syncJob = launch(Dispatchers.IO) {
            try {
                purgeLegacyOfflineSeedsOnce()
                val cachedSpecs = dao.getAll()
                val total = cachedSpecs.size
                if (total == 0) {
                    _syncProgress.value = DeviceCacheSyncProgress(
                        isRunning = false,
                        statusMessage = "No cached devices yet — search any phone or tablet to cache it live"
                    )
                    return@launch
                }

                var done = 0
                for (spec in cachedSpecs) {
                    currentCoroutineContext().ensureActive()
                    _syncProgress.value = DeviceCacheSyncProgress(
                        isRunning = true,
                        completed = done,
                        total = total,
                        currentModel = spec.model,
                        statusMessage = "Refreshing ${spec.model} (${done + 1}/$total)..."
                    )
                    if (spec.gsmArenaUrl.isNotBlank()) {
                        scrapeDeviceSpecPage(spec.gsmArenaUrl, spec)?.let { refreshed ->
                            dao.upsert(refreshed)
                            if (refreshed.imageUrl.isNotBlank()) prefetchImage(refreshed.imageUrl)
                        }
                    } else if (spec.imageUrl.isNotBlank()) {
                        prefetchImage(spec.imageUrl)
                    }
                    done++
                    if (done % 4 == 0) delay(250L)
                }
                _syncProgress.value = DeviceCacheSyncProgress(
                    isRunning = false,
                    completed = total,
                    total = total,
                    statusMessage = "Refreshed $total cached device spec(s) from GSMArena"
                )
            } catch (ce: CancellationException) {
                _syncProgress.value = _syncProgress.value.copy(
                    isRunning = false,
                    statusMessage = "Refresh cancelled"
                )
                throw ce
            } catch (t: Throwable) {
                _syncProgress.value = _syncProgress.value.copy(
                    isRunning = false,
                    statusMessage = "Refresh interrupted: ${t.message ?: "network error"}"
                )
            }
        }
    }

    suspend fun clearAllCachedSpecs() = withContext(Dispatchers.IO) {
        syncJob?.cancel()
        liveSearchCache.evictAll()
        specLruCache.evictAll()
        dao.clearAll()
        _syncProgress.value = DeviceCacheSyncProgress(
            isRunning = false,
            completed = 0,
            total = 0,
            statusMessage = "Cached device specs cleared"
        )
    }

    fun cancelCachedSpecsRefresh() {
        syncJob?.cancel()
        syncJob = null
        _syncProgress.value = _syncProgress.value.copy(
            isRunning = false,
            statusMessage = "Refresh stopped"
        )
    }

    private fun normalizeTrustedImageUrl(rawUrl: String, baseUrl: String): String {
        val normalized = normalizeAbsoluteUrl(rawUrl, baseUrl)
        return if (isTrustedDeviceImageUrl(normalized)) normalized else ""
    }

    internal data class GsmSearchResultLink(
        val title: String,
        val url: String,
        val thumbnailUrl: String,
        val year: Int? = null,
        val displayInches: Double = 0.0
    )

    companion object {
        @Volatile
        private var instance: GsmArenaRepository? = null

        fun getInstance(context: Context): GsmArenaRepository {
            return instance ?: synchronized(this) {
                instance ?: GsmArenaRepository(context.applicationContext).also { instance = it }
            }
        }

        internal fun extractModelYear(text: String): Int? =
            MODEL_YEAR_EXACT_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()

        internal fun extractModelRegionTag(text: String): String? =
            MODEL_REGION_TAG_REGEX.find(text)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT)?.let { raw ->
                when (raw) {
                    "INDIAN", "IN" -> "INDIA"
                    "CN" -> "CHINA"
                    "INTERNATIONAL" -> "INTL"
                    else -> raw
                }
            }

        internal fun extractGsmReleaseId(url: String): Int =
            GSM_RELEASE_ID_REGEX.find(url)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        /**
         * Generation- and region-aware cache key so `Model (2021)` or `Model (China)` never
         * overwrites (or gets overwritten by) an older/different release sharing the same base name.
         */
        internal fun buildGenerationCacheKey(rawModel: String): String {
            val base = SmartQueryEngine.normalizeModelKeyForMatch(rawModel)
            val year = extractModelYear(rawModel)
            val region = extractModelRegionTag(rawModel)
            return buildString {
                append(base)
                if (year != null) append("_Y").append(year)
                if (!region.isNullOrBlank()) append("_R").append(region)
            }
        }

        private fun forceHttpsUrl(rawUrl: String, baseUrl: String = GSM_BASE_URL): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isBlank()) return ""
            return when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
                trimmed.startsWith("//") -> "https:$trimmed"
                else -> "${baseUrl.trimEnd('/')}/${trimmed.trimStart('/')}"
            }
        }

        internal fun isDirectGsmDeviceUrl(effectiveUrl: String): Boolean {
            val trimmed = effectiveUrl.trim()
            return trimmed.contains("gsmarena.com/", ignoreCase = true) &&
                GSM_DIRECT_DEVICE_URL_REGEX.containsMatchIn(trimmed)
        }

        /**
         * Collects candidate device links from GSMArena `res.php3` search result HTML across:
         * 1. `div.makers ul li a`
         * 2. `a.lister-item[href*=.php]`
         * 3. `a.article-link[href*=.php]`
         */
        internal fun extractSearchResultLinks(html: String): List<GsmSearchResultLink> {
            if (html.isBlank()) return emptyList()
            val doc = Jsoup.parse(html, GSM_BASE_URL)
            val selectors = listOf(
                "div.makers ul li a",
                "a.lister-item[href*=.php]",
                "a.article-link[href*=.php]"
            )
            val out = ArrayList<GsmSearchResultLink>()
            val seenUrls = HashSet<String>()
            for (selector in selectors) {
                for (a in doc.select(selector)) {
                    val rawHref = a.attr("href").trim()
                    if (rawHref.isBlank() || rawHref.startsWith("#") || !rawHref.contains(".php")) continue
                    if (NON_DEVICE_HREF_REGEX.containsMatchIn(rawHref)) continue
                    val fullUrl = forceHttpsUrl(a.absUrl("href").ifBlank { rawHref }, GSM_BASE_URL)
                    if (!seenUrls.add(fullUrl)) continue

                    val labelEl = a.selectFirst("strong span")
                        ?: a.selectFirst("span")
                        ?: a.selectFirst("strong")
                        ?: a
                    val title = Jsoup.parse(labelEl.html().replace(BR_TAG_REGEX, " "))
                        .text()
                        .replace(MULTI_WHITESPACE_REGEX, " ")
                        .trim()
                    if (title.length < 2) continue

                    val imgEl = a.selectFirst("img")
                    val imgTitle = imgEl?.attr("title")?.trim().orEmpty()
                    val parsedYear = extractModelYear(title)
                        ?: extractModelYear(imgTitle)
                        ?: extractModelYear(fullUrl)
                    val parsedInches = QUICK_INCHES_REGEX.find(imgTitle)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                        ?: 0.0

                    val rawThumb = imgEl?.absUrl("src")?.trim().orEmpty()
                        .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
                        .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
                        .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
                    val thumbHttps = forceHttpsUrl(rawThumb, GSM_BASE_URL)
                        .takeIf { isTrustedDeviceImageUrl(it) }
                        .orEmpty()

                    out.add(
                        GsmSearchResultLink(
                            title = title,
                            url = fullUrl,
                            thumbnailUrl = thumbHttps,
                            year = parsedYear,
                            displayInches = parsedInches
                        )
                    )
                }
            }
            return out
        }

        /**
         * Generation- & Display-Size-Aware Exact Variant Link Picker:
         * - When [query] includes an explicit year (e.g. `(2021)`), prioritizes that exact year.
         * - Otherwise, prefers the candidate whose display size is closest to [masterDisplayInches]
         *   (when known) and the **newest release** (year descending, then highest GSMArena ID).
         * - Never blindly picks the oldest / shortest result `[0]`.
         */
        internal fun pickExactVariantSearchLink(
            query: String,
            links: List<GsmSearchResultLink>,
            masterDisplayInches: Double? = null
        ): GsmSearchResultLink? {
            if (links.isEmpty()) return null
            val exactMatches = links.filter { link ->
                SmartQueryEngine.matchesExactModelVariant(link.title, query)
            }
            if (exactMatches.isEmpty()) return null
            val targetYear = extractModelYear(query)
            val targetCanonical = SmartQueryEngine.canonicalVariantKey(query)
            val pool = if (targetYear != null) {
                val sameYear = exactMatches.filter { link ->
                    (link.year ?: extractModelYear(link.title) ?: extractModelYear(link.url)) == targetYear
                }
                if (sameYear.isNotEmpty()) sameYear else exactMatches
            } else {
                exactMatches
            }

            fun sizeMatchTier(link: GsmSearchResultLink): Int {
                if (masterDisplayInches == null || masterDisplayInches <= 4.0) return 0
                if (link.displayInches <= 3.5) return 1 // unknown size — allow scraping to verify
                val diff = abs(link.displayInches - masterDisplayInches)
                return when {
                    diff <= 0.12 -> 3
                    diff < EXTREME_DISPLAY_MISMATCH_INCHES -> 2
                    else -> -1 // wild mismatch (e.g. 4.50" vs 6.58")
                }
            }

            return pool.sortedWith(
                compareByDescending<GsmSearchResultLink> { link ->
                    if (targetYear != null &&
                        (link.year ?: extractModelYear(link.title) ?: extractModelYear(link.url)) == targetYear
                    ) 1 else 0
                }
                    .thenByDescending { link -> sizeMatchTier(link) }
                    .thenBy { link ->
                        if (masterDisplayInches != null && masterDisplayInches > 4.0 && link.displayInches > 3.5) {
                            abs(link.displayInches - masterDisplayInches)
                        } else {
                            99.0
                        }
                    }
                    .thenByDescending { link ->
                        link.year ?: extractModelYear(link.title) ?: extractModelYear(link.url) ?: 0
                    }
                    .thenByDescending { link -> extractGsmReleaseId(link.url) }
                    .thenByDescending { link ->
                        if (SmartQueryEngine.canonicalVariantKey(link.title) == targetCanonical) 1 else 0
                    }
                    .thenByDescending { if (it.thumbnailUrl.isNotBlank()) 1 else 0 }
                    .thenBy { it.title.length }
            ).firstOrNull()
        }

        internal fun parseGsmDeviceSpecHtml(
            html: String,
            detailUrl: String,
            backupThumbnailUrl: String? = null,
            fallback: DeviceSpecEntity? = null
        ): DeviceSpecEntity? {
            if (html.isBlank()) return null
            val safeUrl = forceHttpsUrl(detailUrl, GSM_BASE_URL).ifBlank { GSM_BASE_URL }
            val doc = Jsoup.parse(html, safeUrl)
            return parseGsmDeviceSpecDocument(doc, safeUrl, backupThumbnailUrl, fallback)
        }

        internal fun parseGsmDeviceSpecDocument(
            doc: Document,
            detailUrl: String,
            backupThumbnailUrl: String? = null,
            fallback: DeviceSpecEntity? = null
        ): DeviceSpecEntity? {
            val title = doc.selectFirst("h1")?.text()?.trim()
                ?.ifBlank { fallback?.model.orEmpty() }
                ?: fallback?.model.orEmpty()
            if (title.isBlank()) return null

            val imgEl = doc.selectFirst("div.specs-photo-main img")
                ?: doc.selectFirst(".specs-photo-main a img")
            val rawMainImg = imgEl?.absUrl("src")?.trim().orEmpty()
                .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
                .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
                .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
            val mainImgHttps = forceHttpsUrl(rawMainImg, GSM_BASE_URL)
                .takeIf { isTrustedDeviceImageUrl(it) }
                .orEmpty()
            val backupImgHttps = forceHttpsUrl(backupThumbnailUrl.orEmpty(), GSM_BASE_URL)
                .takeIf { isTrustedDeviceImageUrl(it) }
                .orEmpty()
            val fallbackImgHttps = forceHttpsUrl(fallback?.imageUrl.orEmpty(), GSM_BASE_URL)
                .takeIf { isTrustedDeviceImageUrl(it) }
                .orEmpty()
            val imgSrc = mainImgHttps.ifBlank { backupImgHttps }.ifBlank { fallbackImgHttps }

            // Structured `#specs-list` Table Extraction: group rows by `th` (`Display`, `Body`, `Platform`, `Misc`)
            val specSections = LinkedHashMap<String, LinkedHashMap<String, String>>()
            for (table in doc.select("div#specs-list table")) {
                val category = table.selectFirst("th")?.text()?.trim().orEmpty()
                if (category.isBlank()) continue
                val catKey = category.lowercase(Locale.ROOT)
                val rowsMap = specSections.getOrPut(catKey) { LinkedHashMap() }
                var lastTtl = ""
                for (tr in table.select("tr")) {
                    val ttlRaw = tr.selectFirst("td.ttl")?.text()?.trim().orEmpty()
                    val nfoRaw = tr.selectFirst("td.nfo")?.text()?.trim().orEmpty()
                    if (nfoRaw.isBlank()) continue
                    val ttl = ttlRaw.ifBlank { lastTtl }
                    if (ttlRaw.isNotBlank()) lastTtl = ttlRaw
                    if (ttl.isNotBlank()) {
                        val ttlKey = ttl.lowercase(Locale.ROOT)
                        val existing = rowsMap[ttlKey]
                        rowsMap[ttlKey] = if (existing.isNullOrBlank()) nfoRaw else "$existing; $nfoRaw"
                    }
                }
            }

            val bodyRows = specSections["body"].orEmpty()
            val displayRows = specSections["display"].orEmpty()
            val platformRows = specSections["platform"].orEmpty()
            val memoryRows = specSections["memory"].orEmpty()
            val mainCamRows = specSections["main camera"].orEmpty()
            val selfieCamRows = specSections["selfie camera"].orEmpty()
            val batteryRows = specSections["battery"].orEmpty()
            val networkRows = specSections["network"].orEmpty()
            val launchRows = specSections["launch"].orEmpty()
            val miscRows = specSections["misc"].orEmpty()

            val dimensionsText = bodyRows["dimensions"].orEmpty()
                .ifBlank { doc.selectFirst("td[data-spec=dimensions], [data-spec=dimensions]")?.text().orEmpty() }
            val displaySizeText = displayRows["size"].orEmpty()
                .ifBlank { doc.selectFirst("td[data-spec=displaysize], [data-spec=displaysize]")?.text().orEmpty() }
            val displayTypeText = displayRows["type"].orEmpty()
                .ifBlank { doc.selectFirst("td[data-spec=displaytype], [data-spec=displaytype]")?.text().orEmpty() }
            val miscModelsText = miscRows["models"].orEmpty()
                .ifBlank { doc.selectFirst("td[data-spec=models], [data-spec=models]")?.text().orEmpty() }

            // Body -> Dimensions -> Height × Width × Thickness mm
            val dim3Match = DIMENSIONS_MM_REGEX.find(dimensionsText)
            val dimMatch = dim3Match ?: GSM_BODY_DIMENSIONS_REGEX.find(dimensionsText)
            val parsedH = dimMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val parsedW = dimMatch?.groupValues?.getOrNull(2)?.toDoubleOrNull()
            val parsedT = dim3Match?.groupValues?.getOrNull(3)?.toFloatOrNull()?.takeIf { it in 4f..20f }
            val heightMm = parsedH ?: (fallback?.heightMm ?: 0.0)
            val widthMm = parsedW ?: (fallback?.widthMm ?: 0.0)
            val thicknessMm = parsedT ?: fallback?.thicknessMm
            val dimensionsMm = formatDimensionsMmString(heightMm, widthMm, thicknessMm)
                ?: fallback?.dimensionsMm

            // Display -> Size -> inches
            val parsedInches = GSM_DISPLAY_INCHES_REGEX.find(displaySizeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?: DISPLAY_INCHES_REGEX.find(displaySizeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val displayInches = parsedInches ?: (fallback?.displayInches ?: 0.0)
            val screenAreaCm2 = SCREEN_AREA_CM2_REGEX.find(displaySizeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?: (fallback?.screenAreaCm2 ?: 0.0)
            val bodyPct = BODY_RATIO_PCT_REGEX.find(displaySizeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?: (fallback?.bodyToScreenPct ?: 0.0)
            val screenToBodyPct = bodyPct.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f%%", it) }
                ?: fallback?.screenToBodyPct

            val resolvedType = DeviceSpecEntity.inferDeviceType(title, displayInches, fallback?.deviceType)
            // Display -> Type -> Panel + strictly verified Curved / Flat (NEVER fake Flat when unknown)
            val panel = extractDisplayPanelFromText(displayTypeText) ?: fallback?.displayPanel
            val verifiedCurved = extractVerifiedCurvatureFromDisplayType(displayTypeText)
                ?: fallback?.verifiedIsCurved

            // Extended GSMArena fields
            val gsmResolutionRaw = displayRows["resolution"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=displayresolution]")?.text().orEmpty() }
            val resolution = RESOLUTION_VALUE_REGEX.find(gsmResolutionRaw)?.let { m ->
                "${m.groupValues[1]} × ${m.groupValues[2]} px"
            } ?: gsmResolutionRaw.takeIf { it.isNotBlank() } ?: fallback?.resolution

            val refreshRate = extractRefreshRate(displayTypeText) ?: fallback?.refreshRate
            val protectionGlass = displayRows["protection"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=displayprotection]")?.text().orEmpty() }
                .takeIf { it.isNotBlank() } ?: fallback?.protectionGlass
            val processor = platformRows["chipset"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=chipset]")?.text().orEmpty() }
                .takeIf { it.isNotBlank() } ?: fallback?.processor
            val ramStorage = memoryRows["internal"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=internalmemory]")?.text().orEmpty() }
                .takeIf { it.isNotBlank() } ?: fallback?.ramStorage

            val rearRaw = mainCamRows.entries
                .firstOrNull { (k, _) -> k == "triple" || k == "quad" || k == "dual" || k == "single" || k == "penta" }
                ?.value
                ?.ifBlank { null }
                ?: doc.selectFirst("[data-spec=cam1modules]")?.text()?.takeIf { it.isNotBlank() }
            val rearCamera = rearRaw?.let { formatCameraSummary(it) } ?: fallback?.rearCamera

            val frontRaw = selfieCamRows.entries
                .firstOrNull { (k, _) -> k == "single" || k == "dual" }
                ?.value
                ?.ifBlank { null }
                ?: doc.selectFirst("[data-spec=cam2modules]")?.text()?.takeIf { it.isNotBlank() }
            val frontCamera = frontRaw?.let { formatCameraSummary(it) } ?: fallback?.frontCamera

            val batteryTypeRaw = batteryRows["type"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=batdescription1]")?.text().orEmpty() }
            val chargingRaw = batteryRows["charging"].orEmpty()
            val batteryCharging = buildBatteryChargingString(
                capacityText = batteryTypeRaw,
                chargingText = chargingRaw
            ) ?: fallback?.batteryCharging
            val batteryMah = BATTERY_MAH_REGEX.find(batteryTypeRaw)?.groupValues?.getOrNull(1)?.let { "$it mAh" }
                ?: BATTERY_MAH_REGEX.find(batteryCharging.orEmpty())?.groupValues?.getOrNull(1)?.let { "$it mAh" }
                ?: fallback?.batteryMah

            val netRaw = networkRows["technology"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=nettech]")?.text().orEmpty() }
            val networkSupport = buildNetworkSupportString(netRaw) ?: fallback?.networkSupport

            val weightRaw = bodyRows["weight"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=weight]")?.text().orEmpty() }
            val weight = WEIGHT_GRAMS_REGEX.find(weightRaw)?.let { "${it.groupValues[1]} g" }
                ?: weightRaw.takeIf { it.isNotBlank() }
                ?: fallback?.weight

            val colours = miscRows["colors"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=colors]")?.text().orEmpty() }
                .takeIf { it.isNotBlank() } ?: fallback?.colours

            val launchRaw = launchRows["status"].orEmpty()
                .ifBlank { launchRows["announced"].orEmpty() }
            val launchDate = launchRaw.takeIf { it.isNotBlank() }?.let { raw ->
                GSM_STATUS_DATE_REGEX.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() } ?: raw
            } ?: fallback?.launchDate

            val priceRaw = miscRows["price"].orEmpty()
                .ifBlank { doc.selectFirst("[data-spec=price]")?.text().orEmpty() }
            val indiaPrice = INR_PRICE_TEXT_REGEX.find(priceRaw)?.value?.replace(MULTI_WHITESPACE_REGEX, " ")
                ?: fallback?.indiaPrice

            // Misc -> Models + Known as / Versions / Comment aliases
            val knownAs = LinkedHashSet<String>()
            fallback?.knownAsList()?.forEach { knownAs.add(it) }
            val commentAndVersionText = buildString {
                append(doc.selectFirst("p[data-spec=comment]")?.text().orEmpty())
                append(' ')
                for (rows in specSections.values) {
                    for ((ttlKey, nfoVal) in rows) {
                        if (ttlKey.contains("known as") || ttlKey.contains("versions")) {
                            append(nfoVal)
                            append(". ")
                        }
                    }
                }
            }
            parseKnownAsPhrases(commentAndVersionText, title).forEach { knownAs.add(it) }
            parseMiscModelCodes(miscModelsText, title).forEach { knownAs.add(it) }

            val key = buildGenerationCacheKey(title)
            return DeviceSpecEntity(
                modelKey = key,
                model = title,
                brand = extractBrandFromModel(title),
                deviceType = resolvedType,
                heightMm = heightMm,
                widthMm = widthMm,
                screenAreaCm2 = screenAreaCm2,
                bodyToScreenPct = bodyPct,
                displayInches = displayInches,
                isCurved = verifiedCurved == true,
                cutoutType = fallback?.verifiedCutoutType.orEmpty(),
                knownAsJson = DeviceSpecEntity.encodeStringListJson(knownAs),
                imageUrl = imgSrc,
                gsmArenaUrl = forceHttpsUrl(detailUrl, GSM_BASE_URL),
                lastUpdated = System.currentTimeMillis(),
                isOfflineSeed = false,
                verifiedInches = (parsedInches ?: displayInches.takeIf { it > 4.0 })?.toFloat(),
                verifiedIsCurved = verifiedCurved,
                displayPanel = panel,
                verifiedCutoutType = fallback?.verifiedCutoutType,
                verifiedHeightMm = (parsedH ?: heightMm.takeIf { it > 0.0 })?.toFloat(),
                verifiedWidthMm = (parsedW ?: widthMm.takeIf { it > 0.0 })?.toFloat(),
                resolution = resolution,
                refreshRate = refreshRate,
                protectionGlass = protectionGlass,
                processor = processor,
                ramStorage = ramStorage,
                rearCamera = rearCamera,
                frontCamera = frontCamera,
                batteryCharging = batteryCharging,
                networkSupport = networkSupport,
                weight = weight,
                colours = colours,
                launchDate = launchDate,
                indiaPrice = indiaPrice,
                dimensionsMm = dimensionsMm,
                thicknessMm = thicknessMm,
                screenToBodyPct = screenToBodyPct,
                batteryMah = batteryMah
            )
        }

        internal fun extractDisplayPanelFromText(text: String): String? {
            val raw = DISPLAY_PANEL_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim() ?: return null
            return raw.replace(MULTI_WHITESPACE_REGEX, " ").let { normalized ->
                when {
                    normalized.equals("amoled", ignoreCase = true) -> "AMOLED"
                    normalized.equals("oled", ignoreCase = true) -> "OLED"
                    normalized.equals("poled", ignoreCase = true) ||
                        normalized.equals("p-oled", ignoreCase = true) -> "P-OLED"
                    normalized.equals("ips lcd", ignoreCase = true) -> "IPS LCD"
                    normalized.equals("pls lcd", ignoreCase = true) -> "PLS LCD"
                    normalized.equals("ltps ips lcd", ignoreCase = true) -> "LTPS IPS LCD"
                    normalized.equals("tft", ignoreCase = true) ||
                        normalized.equals("tft lcd", ignoreCase = true) -> "TFT LCD"
                    else -> normalized
                }
            }
        }

        /**
         * Strictly detects Curved (`true` for "curved", "2.5D", "3D curved", "edge") vs Flat
         * (`false` ONLY when "flat" is explicitly indicated). Returns `null` when neither is
         * explicitly stated — NEVER fakes "Flat".
         */
        internal fun extractVerifiedCurvatureFromDisplayType(displayTypeText: String): Boolean? {
            if (displayTypeText.isBlank()) return null
            if (CURVED_DISPLAY_EXPLICIT_REGEX.containsMatchIn(displayTypeText)) return true
            if (FLAT_DISPLAY_EXPLICIT_REGEX.containsMatchIn(displayTypeText)) return false
            return null
        }

        private fun parseKnownAsPhrases(text: String, primaryModel: String): List<String> {
            if (text.isBlank()) return emptyList()
            val out = ArrayList<String>()
            for (match in KNOWN_AS_PHRASE_REGEX.findAll(text)) {
                val segment = match.groupValues[1]
                segment.split(KNOWN_AS_SPLIT_REGEX)
                    .map { it.trim().replace(KNOWN_AS_REGION_REGEX, "").trim() }
                    .filter { it.length in 3..40 && !it.equals(primaryModel, ignoreCase = true) && it.any(Char::isDigit) }
                    .forEach { out.add(it) }
            }
            return out
        }

        private fun parseMiscModelCodes(miscModelsText: String, primaryModel: String): List<String> {
            if (miscModelsText.isBlank()) return emptyList()
            val out = ArrayList<String>()
            for (part in miscModelsText.split(MODEL_CODE_SPLIT_REGEX)) {
                val cleaned = part.trim()
                if (cleaned.length in 3..28 &&
                    cleaned.any(Char::isDigit) &&
                    !cleaned.equals(primaryModel, ignoreCase = true) &&
                    MODEL_CODE_VALID_REGEX.matches(cleaned)
                ) {
                    out.add(cleaned)
                }
            }
            return out
        }

        internal data class SmartprixProductCard(
            val title: String,
            val url: String,
            val thumbnailUrl: String,
            val summaryText: String,
            val price: String = ""
        )

        /**
         * Extracts candidate mobile product cards from Smartprix search HTML
         * (`https://www.smartprix.com/mobiles/?q=...`) using:
         * `div.sm-product a.name, a[href*="/mobiles/"][href*="-ppd"]`.
         */
        internal fun extractSmartprixSearchCards(html: String): List<SmartprixProductCard> {
            if (html.isBlank()) return emptyList()
            val doc = Jsoup.parse(html, SMARTPRIX_BASE_URL)
            val anchors = doc.select("""div.sm-product a.name, a[href*="/mobiles/"][href*="-ppd"]""")
            val out = ArrayList<SmartprixProductCard>()
            val seenUrls = HashSet<String>()

            for (a in anchors) {
                val rawHref = a.attr("href").trim()
                if (rawHref.isBlank() || !rawHref.contains("/mobiles/", ignoreCase = true)) continue
                val fullUrl = forceHttpsUrl(a.absUrl("href").ifBlank { rawHref }, SMARTPRIX_BASE_URL)
                if (!seenUrls.add(fullUrl)) continue

                val container = a.closest("div.sm-product") ?: a.parent() ?: a
                val rawTitle = a.text().trim()
                    .ifBlank { container.selectFirst("a.name, h2, h3")?.text()?.trim().orEmpty() }
                    .replace(SMARTPRIX_TITLE_SUFFIX_REGEX, "")
                    .replace(MULTI_WHITESPACE_REGEX, " ")
                    .trim()
                if (rawTitle.length < 2) continue

                val imgEl = container.selectFirst("img")
                val rawThumb = imgEl?.absUrl("src")?.trim().orEmpty()
                    .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
                    .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
                    .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
                val thumbUrl = forceHttpsUrl(rawThumb, SMARTPRIX_BASE_URL)
                    .takeIf { isTrustedDeviceImageUrl(it) }
                    .orEmpty()

                val summary = container.select("ul.sm-feat, .sm-feat, .sm-specs").text().trim()
                    .ifBlank { container.text().trim() }

                val priceRaw = container.selectFirst("span.price, div.price")?.text()?.trim().orEmpty()
                val price = INR_PRICE_TEXT_REGEX.find(priceRaw)?.value
                    ?.replace(MULTI_WHITESPACE_REGEX, " ")
                    .orEmpty()

                out.add(
                    SmartprixProductCard(
                        title = rawTitle,
                        url = fullUrl,
                        thumbnailUrl = thumbUrl,
                        summaryText = summary,
                        price = price
                    )
                )
            }
            return out
        }

        /**
         * Generation- & Display-Size-Aware Exact Variant Picker for Smartprix:
         * - Matches exact year when [query] specifies one (e.g. `(2021)`).
         * - Otherwise prefers closest display size to [masterDisplayInches] and newest release year.
         */
        internal fun pickExactSmartprixCard(
            query: String,
            cards: List<SmartprixProductCard>,
            masterDisplayInches: Double? = null
        ): SmartprixProductCard? {
            if (cards.isEmpty()) return null
            val exactMatches = cards.filter { card ->
                SmartQueryEngine.matchesExactModelVariant(card.title, query)
            }
            if (exactMatches.isEmpty()) return null
            val targetYear = extractModelYear(query)
            val targetCanonical = SmartQueryEngine.canonicalVariantKey(query)
            val pool = if (targetYear != null) {
                val sameYear = exactMatches.filter { card ->
                    (extractModelYear(card.title) ?: extractModelYear(card.summaryText)) == targetYear
                }
                if (sameYear.isNotEmpty()) sameYear else exactMatches
            } else {
                exactMatches
            }

            fun cardInches(card: SmartprixProductCard): Double =
                DISPLAY_INCHES_REGEX.find(card.summaryText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0

            fun cardYear(card: SmartprixProductCard): Int =
                extractModelYear(card.title) ?: extractModelYear(card.summaryText) ?: 0

            fun sizeMatchTier(card: SmartprixProductCard): Int {
                if (masterDisplayInches == null || masterDisplayInches <= 4.0) return 0
                val inches = cardInches(card)
                if (inches <= 3.5) return 1
                val diff = abs(inches - masterDisplayInches)
                return when {
                    diff <= 0.12 -> 3
                    diff < EXTREME_DISPLAY_MISMATCH_INCHES -> 2
                    else -> -1
                }
            }

            return pool.sortedWith(
                compareByDescending<SmartprixProductCard> { card ->
                    if (targetYear != null && cardYear(card) == targetYear) 1 else 0
                }
                    .thenByDescending { sizeMatchTier(it) }
                    .thenBy { card ->
                        val inches = cardInches(card)
                        if (masterDisplayInches != null && masterDisplayInches > 4.0 && inches > 3.5) {
                            abs(inches - masterDisplayInches)
                        } else {
                            99.0
                        }
                    }
                    .thenByDescending { cardYear(it) }
                    .thenByDescending {
                        if (SmartQueryEngine.canonicalVariantKey(it.title) == targetCanonical) 1 else 0
                    }
                    .thenByDescending { if (it.thumbnailUrl.isNotBlank()) 1 else 0 }
                    .thenBy { it.title.length }
            ).firstOrNull()
        }

        internal fun parseSmartprixCardSummary(
            card: SmartprixProductCard,
            fallback: DeviceSpecEntity? = null
        ): DeviceSpecEntity? {
            val title = card.title.trim()
            if (title.isBlank()) return null

            val inches = DISPLAY_INCHES_REGEX.find(card.summaryText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?: (fallback?.displayInches ?: 0.0)
            val resolvedType = DeviceSpecEntity.inferDeviceType(title, inches, fallback?.deviceType)
            val (hMm, wMm) = extractBodyDimensionsMm(
                card.summaryText,
                isTablet = resolvedType == DeviceSpecEntity.DEVICE_TYPE_TABLET
            )
            val finalH = if (hMm > 0.0) hMm else (fallback?.heightMm ?: 0.0)
            val finalW = if (wMm > 0.0) wMm else (fallback?.widthMm ?: 0.0)
            val panel = extractDisplayPanelFromText(card.summaryText) ?: fallback?.displayPanel
            val verifiedCurved = extractVerifiedCurvatureFromDisplayType(card.summaryText)
                ?: fallback?.verifiedIsCurved
            val verifiedCutout = extractCutoutFromSpecText(card.summaryText, title, resolvedType)
                ?: fallback?.verifiedCutoutType
            val imgUrl = card.thumbnailUrl.takeIf { isTrustedDeviceImageUrl(it) }
                ?: fallback?.imageUrl?.takeIf { isTrustedDeviceImageUrl(it) }
                .orEmpty()

            if (imgUrl.isBlank() && inches <= 4.0 && finalH <= 0.0) return null

            val resolution = RESOLUTION_VALUE_REGEX.find(card.summaryText)?.let { m ->
                "${m.groupValues[1]} × ${m.groupValues[2]} px"
            } ?: fallback?.resolution
            val refreshRate = extractRefreshRate(card.summaryText) ?: fallback?.refreshRate
            val ramStorage = MEMORY_RAM_PAIR_REGEX.find(card.summaryText)?.let { m ->
                "${m.groupValues[1].trim()} RAM, ${m.groupValues[2].trim()}"
            } ?: fallback?.ramStorage
            val batteryCharging = BATTERY_MAH_REGEX.find(card.summaryText)?.let { m ->
                val mah = "${m.groupValues[1]} mAh"
                val wMatch = Regex("""\b(\d{2,3}W\s*(?:Fast|Wired|SuperVOOC|FlashCharge)?\s*(?:Charging)?)\b""", RegexOption.IGNORE_CASE)
                    .find(card.summaryText)?.groupValues?.getOrNull(1)?.trim()
                if (!wMatch.isNullOrBlank()) "$mah, $wMatch" else mah
            } ?: fallback?.batteryCharging
            val indiaPrice = card.price.takeIf { it.isNotBlank() } ?: fallback?.indiaPrice

            val key = SmartQueryEngine.normalizeModelKeyForMatch(title)
            return DeviceSpecEntity(
                modelKey = key,
                model = title,
                brand = extractBrandFromModel(title),
                deviceType = resolvedType,
                heightMm = finalH,
                widthMm = finalW,
                displayInches = inches,
                isCurved = verifiedCurved == true,
                cutoutType = verifiedCutout.orEmpty(),
                knownAsJson = fallback?.knownAsJson ?: "[]",
                imageUrl = imgUrl,
                gsmArenaUrl = fallback?.gsmArenaUrl.orEmpty(),
                lastUpdated = System.currentTimeMillis(),
                isOfflineSeed = false,
                verifiedInches = inches.takeIf { it > 4.0 }?.toFloat(),
                verifiedIsCurved = verifiedCurved,
                displayPanel = panel,
                verifiedCutoutType = verifiedCutout,
                verifiedHeightMm = finalH.takeIf { it > 0.0 }?.toFloat(),
                verifiedWidthMm = finalW.takeIf { it > 0.0 }?.toFloat(),
                resolution = resolution,
                refreshRate = refreshRate,
                ramStorage = ramStorage,
                batteryCharging = batteryCharging,
                indiaPrice = indiaPrice
            )
        }

        /**
         * Parses a Smartprix product detail page (`Full Specs` tables + header photo) for official
         * title, image URL, `Dimensions` (`Height × Width mm`), `Display size` (`inches`), panel,
         * cutout (`Punch Hole` / `Water Drop Notch`), `Curved` vs `Flat` display notes, and all
         * extended "More details" specifications (without ever guessing unverified values).
         */
        internal fun parseSmartprixDetailHtml(
            html: String,
            card: SmartprixProductCard? = null,
            fallback: DeviceSpecEntity? = null
        ): DeviceSpecEntity? {
            if (html.isBlank()) return null
            val doc = Jsoup.parse(html, card?.url ?: SMARTPRIX_BASE_URL)
            val rawTitle = doc.selectFirst("h1")?.text()?.trim()
                ?.replace(SMARTPRIX_TITLE_SUFFIX_REGEX, "")
                ?.replace(MULTI_WHITESPACE_REGEX, " ")
                ?.trim()
                ?.ifBlank { card?.title.orEmpty() }
                ?: card?.title.orEmpty()
            if (rawTitle.isBlank()) return null

            val imgEl = doc.selectFirst("div.pg-prd-img img, .sm-img-slider img, div.sm-product-img img")
            val ogImg = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim().orEmpty()
            val rawImg = imgEl?.absUrl("src")?.trim().orEmpty()
                .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
                .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
                .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
                .ifBlank { ogImg }
                .ifBlank { card?.thumbnailUrl.orEmpty() }
                .ifBlank { fallback?.imageUrl.orEmpty() }
            val imgUrl = forceHttpsUrl(rawImg, SMARTPRIX_BASE_URL)
                .takeIf { isTrustedDeviceImageUrl(it) }
                ?: card?.thumbnailUrl?.takeIf { isTrustedDeviceImageUrl(it) }
                ?: fallback?.imageUrl?.takeIf { isTrustedDeviceImageUrl(it) }
                .orEmpty()

            val specRows = LinkedHashMap<String, String>()
            val specRowValues = LinkedHashMap<String, MutableList<String>>()
            for (tr in doc.select("table tr")) {
                val cells = tr.select("td, th")
                if (cells.size >= 2) {
                    val label = cells[0].text().trim().lowercase(Locale.ROOT)
                    val value = cells[1].text().trim()
                    if (label.isNotBlank() && value.isNotBlank()) {
                        specRowValues.getOrPut(label) { mutableListOf() }.add(value)
                        val existing = specRows[label]
                        specRows[label] = if (existing.isNullOrBlank()) value else "$existing; $value"
                    }
                }
            }

            val dimensionsRow = specRows["dimensions"].orEmpty()
            val heightRow = specRows["height"].orEmpty()
            val widthRow = specRows["width"].orEmpty()
            // Note: Smartprix uses "Size" for BOTH Display (inches/resolution/Hz) and Battery (mAh)
            val allSizeValues = specRowValues["size"].orEmpty()
            val displaySizeRow = allSizeValues.firstOrNull {
                DISPLAY_INCHES_REGEX.containsMatchIn(it) || RESOLUTION_VALUE_REGEX.containsMatchIn(it)
            } ?: specRows["display size"].orEmpty().ifBlank { specRows["screen size"].orEmpty() }
            val batterySizeRow = allSizeValues.firstOrNull {
                BATTERY_MAH_REGEX.containsMatchIn(it)
            } ?: specRows["battery"].orEmpty().ifBlank { specRows["capacity"].orEmpty() }

            val allTypeValues = specRowValues["type"].orEmpty()
            val displayTypeRow = allTypeValues.firstOrNull {
                !it.contains("battery", ignoreCase = true)
            } ?: specRows["display type"].orEmpty().ifBlank { specRows["display"].orEmpty() }

            val notchRow = specRows["notch"].orEmpty()
                .ifBlank { specRows["screen design"].orEmpty() }
            val featuresRow = specRows["features"].orEmpty()
                .ifBlank { specRows["other display features"].orEmpty() }

            val displayCombined = listOf(
                displaySizeRow,
                displayTypeRow,
                notchRow,
                featuresRow,
                card?.summaryText.orEmpty()
            ).filter { it.isNotBlank() }.joinToString(" ")

            val dimensionsCombined = buildString {
                if (dimensionsRow.isNotBlank()) append(dimensionsRow).append(' ')
                if (heightRow.isNotBlank()) append("Height ").append(heightRow).append(' ')
                if (widthRow.isNotBlank()) append("Width ").append(widthRow).append(' ')
                if (isBlank()) append(doc.select("table").text())
            }

            val parsedInches = DISPLAY_INCHES_REGEX.find(displayCombined)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val displayInches = parsedInches ?: (fallback?.displayInches ?: 0.0)
            val resolvedType = DeviceSpecEntity.inferDeviceType(rawTitle, displayInches, fallback?.deviceType)
            val isTablet = resolvedType == DeviceSpecEntity.DEVICE_TYPE_TABLET

            val (parsedH, parsedW) = extractBodyDimensionsMm(dimensionsCombined, isTablet)
            val finalH = if (parsedH > 0.0) parsedH else (fallback?.heightMm ?: 0.0)
            val finalW = if (parsedW > 0.0) parsedW else (fallback?.widthMm ?: 0.0)
            val parsedThickness = DIMENSIONS_MM_REGEX.find(dimensionsCombined)?.groupValues?.getOrNull(3)
                ?.toFloatOrNull()?.takeIf { it in 4f..20f }
                ?: fallback?.thicknessMm
            val spDimensionsMm = formatDimensionsMmString(finalH, finalW, parsedThickness)
                ?: fallback?.dimensionsMm
            val spScreenToBodyPct = BODY_RATIO_PCT_REGEX.find(displayCombined)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?.let { String.format(Locale.US, "%.1f%%", it) }
                ?: fallback?.screenToBodyPct

            val panel = extractDisplayPanelFromText(displayCombined) ?: fallback?.displayPanel
            val verifiedCurved = extractVerifiedCurvatureFromDisplayType(displayCombined)
                ?: fallback?.verifiedIsCurved
            val verifiedCutout = extractCutoutFromSpecText(displayCombined, rawTitle, resolvedType)
                ?: fallback?.verifiedCutoutType

            // Extended More Details fields (strictly real values, null if missing)
            val resolutionSource = specRows["resolution"].orEmpty()
                .ifBlank { displaySizeRow }
                .ifBlank { card?.summaryText.orEmpty() }
            val resolution = RESOLUTION_VALUE_REGEX.find(resolutionSource)?.let { m ->
                val ppiText = specRows["ppi"]?.trim()?.takeIf { it.isNotBlank() }
                val base = "${m.groupValues[1]} × ${m.groupValues[2]} px"
                if (ppiText != null) "$base ($ppiText)" else base
            } ?: fallback?.resolution

            val refreshRate = extractRefreshRate(
                listOf(
                    specRows["refresh rate"].orEmpty(),
                    displaySizeRow,
                    displayTypeRow,
                    featuresRow,
                    card?.summaryText.orEmpty()
                ).joinToString(" ")
            ) ?: fallback?.refreshRate

            val protectionGlass = specRows["glass type"].orEmpty()
                .ifBlank { specRows["protection"].orEmpty() }
                .ifBlank { specRows["screen protection"].orEmpty() }
                .trim()
                .takeIf { it.isNotBlank() && !it.equals("yes", true) && !it.equals("no", true) }
                ?: fallback?.protectionGlass

            val processor = specRows["chipset"].orEmpty()
                .ifBlank { specRows["processor"].orEmpty() }
                .trim()
                .takeIf { it.isNotBlank() }
                ?: fallback?.processor

            val ramVal = specRows["ram"]?.trim()?.takeIf { it.isNotBlank() }
            val storageVal = specRows["storage"]?.trim()?.takeIf { it.isNotBlank() }
                ?: specRows["internal storage"]?.trim()?.takeIf { it.isNotBlank() }
            val ramStorage = when {
                ramVal != null && storageVal != null -> "$ramVal RAM, $storageVal"
                ramVal != null -> "$ramVal RAM"
                storageVal != null -> storageVal
                else -> MEMORY_RAM_PAIR_REGEX.find(card?.summaryText.orEmpty())?.let {
                    "${it.groupValues[1].trim()} RAM, ${it.groupValues[2].trim()}"
                }
            } ?: fallback?.ramStorage

            val rearCamera = specRows["rear camera"]?.takeIf { it.isNotBlank() }?.let { raw ->
                formatCameraSummary(raw)
            } ?: fallback?.rearCamera

            val frontCamera = specRows["front camera"]?.takeIf { it.isNotBlank() }?.let { raw ->
                formatCameraSummary(raw)
            } ?: fallback?.frontCamera

            val chargingParts = buildList {
                specRows["fast charging"]?.trim()?.takeIf {
                    it.isNotBlank() && !it.equals("no", ignoreCase = true)
                }?.let { add(cleanYesPrefix(it)) }
                specRows["wireless charging"]?.trim()?.takeIf {
                    it.isNotBlank() && !it.equals("no", ignoreCase = true)
                }?.let { add(cleanYesPrefix(it)) }
            }.distinct().joinToString(", ")

            val batteryCharging = buildBatteryChargingString(
                capacityText = batterySizeRow,
                chargingText = chargingParts
            ) ?: fallback?.batteryCharging
            val spBatteryMah = BATTERY_MAH_REGEX.find(batterySizeRow)?.groupValues?.getOrNull(1)?.let { "$it mAh" }
                ?: BATTERY_MAH_REGEX.find(batteryCharging.orEmpty())?.groupValues?.getOrNull(1)?.let { "$it mAh" }
                ?: fallback?.batteryMah

            val netSupportList = buildList {
                val v5g = specRows["5g"].orEmpty()
                val v4g = specRows["4g"].orEmpty()
                val v3g = specRows["3g"].orEmpty()
                if (v4g.equals("yes", true) || v4g.contains("lte", true)) add("4G")
                if (v5g.equals("yes", true) || v5g.contains("nr", true)) add("5G")
                if (isEmpty()) {
                    if (v3g.equals("yes", true)) add("3G")
                }
            }
            val networkSupport = netSupportList
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
                ?: buildNetworkSupportString(card?.summaryText.orEmpty())
                ?: fallback?.networkSupport

            val weight = specRows["weight"]?.trim()?.takeIf {
                it.isNotBlank() && !it.equals("no", ignoreCase = true)
            } ?: fallback?.weight

            val colours = (specRows["colors"] ?: specRows["colours"])
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("no", ignoreCase = true) }
                ?: fallback?.colours

            val launchDate = (specRows["release date"] ?: specRows["launch date"] ?: specRows["announced"])
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: fallback?.launchDate

            val indiaPrice = extractSmartprixIndiaPrice(doc, card?.price)
                ?: fallback?.indiaPrice

            val key = buildGenerationCacheKey(rawTitle)
            return DeviceSpecEntity(
                modelKey = key,
                model = rawTitle,
                brand = extractBrandFromModel(rawTitle),
                deviceType = resolvedType,
                heightMm = finalH,
                widthMm = finalW,
                displayInches = displayInches,
                isCurved = verifiedCurved == true,
                cutoutType = verifiedCutout.orEmpty(),
                knownAsJson = fallback?.knownAsJson ?: "[]",
                imageUrl = imgUrl,
                gsmArenaUrl = fallback?.gsmArenaUrl.orEmpty(),
                lastUpdated = System.currentTimeMillis(),
                isOfflineSeed = false,
                verifiedInches = (parsedInches ?: displayInches.takeIf { it > 4.0 })?.toFloat(),
                verifiedIsCurved = verifiedCurved,
                displayPanel = panel,
                verifiedCutoutType = verifiedCutout,
                verifiedHeightMm = (parsedH.takeIf { it > 0.0 } ?: finalH.takeIf { it > 0.0 })?.toFloat(),
                verifiedWidthMm = (parsedW.takeIf { it > 0.0 } ?: finalW.takeIf { it > 0.0 })?.toFloat(),
                resolution = resolution,
                refreshRate = refreshRate,
                protectionGlass = protectionGlass,
                processor = processor,
                ramStorage = ramStorage,
                rearCamera = rearCamera,
                frontCamera = frontCamera,
                batteryCharging = batteryCharging,
                networkSupport = networkSupport,
                weight = weight,
                colours = colours,
                launchDate = launchDate,
                indiaPrice = indiaPrice,
                dimensionsMm = spDimensionsMm,
                thicknessMm = parsedThickness,
                screenToBodyPct = spScreenToBodyPct,
                batteryMah = spBatteryMah
            )
        }

        internal fun parseDeviceSpecificationsDetailHtml(
            html: String,
            best: AutocompletePhoneItem? = null,
            partialSpec: DeviceSpecEntity? = null
        ): DeviceSpecEntity? {
            if (html.isBlank()) return null
            val doc = Jsoup.parse(html, DEVICESPECS_BASE_URL)
            return parseDeviceSpecificationsDetailDocument(doc, best, partialSpec)
        }

        internal fun parseDeviceSpecificationsDetailDocument(
            doc: Document,
            best: AutocompletePhoneItem? = null,
            partialSpec: DeviceSpecEntity? = null
        ): DeviceSpecEntity? {
            val pageTitle = doc.selectFirst("header h1, h1")?.text()?.trim()
                ?.replace(DEVICESPECS_TITLE_SUFFIX_REGEX, "")
                ?.trim()
                ?.ifBlank { best?.model.orEmpty() }
                ?: best?.model.orEmpty()
            if (pageTitle.isBlank()) return null

            val imgEl = doc.selectFirst("img[src*=/images/model/], img[data-src*=/images/model/], #model-brief-specifications img")
            val rawImg = imgEl?.absUrl("src")?.trim().orEmpty()
                .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
                .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
                .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
                .ifBlank { best?.imageUrl.orEmpty() }
            val imgUrl = forceHttpsUrl(rawImg, DEVICESPECS_BASE_URL)
                .takeIf { isTrustedDeviceImageUrl(it) }
                ?: best?.imageUrl?.takeIf { isTrustedDeviceImageUrl(it) }
                .orEmpty()

            val specRows = LinkedHashMap<String, String>()
            for (tr in doc.select("table.model-information-table tr, table tr")) {
                val cells = tr.select("td, th")
                if (cells.size >= 2) {
                    val label = cells[0].text().trim().lowercase(Locale.ROOT)
                    val value = cells[1].text().trim()
                    if (label.isNotBlank() && value.isNotBlank()) {
                        val existing = specRows[label]
                        specRows[label] = if (existing.isNullOrBlank()) value else "$existing; $value"
                    }
                }
            }

            val briefText = doc.select(".model-brief-facts").text()
            val tableText = doc.select("table.model-information-table").text()
            val briefAndTables = "$briefText $tableText".trim()

            val diagonalSizeRow = specRows["diagonal size"].orEmpty()
                .ifBlank { specRows["display size"].orEmpty() }
                .ifBlank { specRows["size"].orEmpty() }
            val displayTypeRow = specRows["display type"].orEmpty()
                .ifBlank { specRows["type"].orEmpty() }
                .ifBlank { specRows["features"].orEmpty() }
                .ifBlank { briefAndTables }

            val inches = DIAGONAL_SIZE_INCHES_REGEX.find(diagonalSizeRow)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?: DISPLAY_INCHES_REGEX.find(briefAndTables)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?: (best?.displayInches ?: 0.0)
            val isTablet = DeviceSpecEntity.inferDeviceType(pageTitle, inches, partialSpec?.deviceType) ==
                DeviceSpecEntity.DEVICE_TYPE_TABLET
            val resolvedType = if (isTablet) DeviceSpecEntity.DEVICE_TYPE_TABLET else DeviceSpecEntity.DEVICE_TYPE_PHONE
            val (hMm, wMm) = extractBodyDimensionsMm(briefAndTables, isTablet)
            val finalH = if (hMm > 0.0) hMm else (best?.heightMm ?: 0.0)
            val finalW = if (wMm > 0.0) wMm else (best?.widthMm ?: 0.0)
            val dsThickness = DIMENSIONS_MM_REGEX.find(briefAndTables)?.groupValues?.getOrNull(3)
                ?.toFloatOrNull()?.takeIf { it in 4f..20f }
                ?: partialSpec?.thicknessMm
            val dsDimensionsMm = formatDimensionsMmString(finalH, finalW, dsThickness)
                ?: partialSpec?.dimensionsMm
            val dsScreenToBodyPct = BODY_RATIO_PCT_REGEX.find(briefAndTables)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?.let { String.format(Locale.US, "%.1f%%", it) }
                ?: partialSpec?.screenToBodyPct
            val panel = extractDisplayPanelFromText(displayTypeRow)
                ?: extractDisplayPanelFromText(briefAndTables)
            val verifiedCurved = extractVerifiedCurvatureFromDisplayType(displayTypeRow)
            val verifiedCutout = extractCutoutFromSpecText(briefAndTables, pageTitle, resolvedType)

            val resolution = specRows["resolution"]?.let { res ->
                RESOLUTION_VALUE_REGEX.find(res)?.let { "${it.groupValues[1]} × ${it.groupValues[2]} px" } ?: res
            } ?: partialSpec?.resolution
            val refreshRate = specRows["refresh rate"]?.let(::extractRefreshRate)
                ?: extractRefreshRate(displayTypeRow)
                ?: partialSpec?.refreshRate
            val protectionGlass = (specRows["protection"] ?: specRows["glass type"])
                ?.takeIf { it.isNotBlank() }
                ?: partialSpec?.protectionGlass
            val processor = (specRows["soc"] ?: specRows["chipset"] ?: specRows["cpu"])
                ?.takeIf { it.isNotBlank() }
                ?: partialSpec?.processor
            val ramVal = specRows["ram"]?.takeIf { it.isNotBlank() }
            val storageVal = specRows["storage"]?.takeIf { it.isNotBlank() }
            val ramStorage = when {
                ramVal != null && storageVal != null -> "$ramVal RAM, $storageVal"
                ramVal != null -> "$ramVal RAM"
                storageVal != null -> storageVal
                else -> partialSpec?.ramStorage
            }
            val weight = specRows["weight"]?.let { WEIGHT_GRAMS_REGEX.find(it)?.let { m -> "${m.groupValues[1]} g" } ?: it }
                ?.takeIf { it.isNotBlank() }
                ?: partialSpec?.weight
            val colours = (specRows["colors"] ?: specRows["colours"])
                ?.takeIf { it.isNotBlank() }
                ?: partialSpec?.colours
            val batteryCharging = buildBatteryChargingString(
                capacityText = specRows["capacity"] ?: specRows["battery"] ?: briefAndTables,
                chargingText = specRows["fast charging"] ?: specRows["charging"].orEmpty()
            ) ?: partialSpec?.batteryCharging
            val dsBatteryMah = BATTERY_MAH_REGEX.find(specRows["capacity"] ?: specRows["battery"] ?: batteryCharging.orEmpty())
                ?.groupValues?.getOrNull(1)?.let { "$it mAh" }
                ?: partialSpec?.batteryMah
            val rearCamera = (specRows["rear camera"] ?: specRows["primary camera"])?.let(::formatCameraSummary)
                ?: partialSpec?.rearCamera
            val frontCamera = (specRows["front camera"] ?: specRows["secondary camera"])?.let(::formatCameraSummary)
                ?: partialSpec?.frontCamera
            val networkSupport = buildNetworkSupportString(
                listOf(specRows["mobile network technologies"].orEmpty(), briefAndTables).joinToString(" ")
            ) ?: partialSpec?.networkSupport

            return DeviceSpecEntity(
                modelKey = buildGenerationCacheKey(pageTitle).ifBlank { best?.modelKey ?: "" },
                model = pageTitle,
                brand = extractBrandFromModel(pageTitle).ifBlank { best?.brand.orEmpty() },
                deviceType = resolvedType,
                heightMm = finalH,
                widthMm = finalW,
                displayInches = inches,
                isCurved = verifiedCurved == true,
                cutoutType = verifiedCutout.orEmpty(),
                imageUrl = imgUrl,
                gsmArenaUrl = "",
                lastUpdated = System.currentTimeMillis(),
                isOfflineSeed = false,
                verifiedInches = inches.takeIf { it > 4.0 }?.toFloat(),
                verifiedIsCurved = verifiedCurved,
                displayPanel = panel,
                verifiedCutoutType = verifiedCutout,
                verifiedHeightMm = finalH.takeIf { it > 0.0 }?.toFloat(),
                verifiedWidthMm = finalW.takeIf { it > 0.0 }?.toFloat(),
                resolution = resolution,
                refreshRate = refreshRate,
                protectionGlass = protectionGlass,
                processor = processor,
                ramStorage = ramStorage,
                rearCamera = rearCamera,
                frontCamera = frontCamera,
                batteryCharging = batteryCharging,
                networkSupport = networkSupport,
                weight = weight,
                colours = colours,
                launchDate = partialSpec?.launchDate,
                indiaPrice = partialSpec?.indiaPrice,
                dimensionsMm = dsDimensionsMm,
                thicknessMm = dsThickness,
                screenToBodyPct = dsScreenToBodyPct,
                batteryMah = dsBatteryMah
            )
        }

        internal fun extractBodyDimensionsMm(text: String, isTablet: Boolean): Pair<Double, Double> {
            for (match in DIMENSIONS_MM_REGEX.findAll(text)) {
                val a = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: continue
                val b = match.groupValues.getOrNull(2)?.toDoubleOrNull() ?: continue
                val high = maxOf(a, b)
                val low = minOf(a, b)
                val valid = if (isTablet) {
                    high in 180.0..360.0 && low in 110.0..260.0
                } else {
                    high in 110.0..205.0 && low in 50.0..105.0
                }
                if (valid) return high to low
            }
            val hVal = HEIGHT_FIELD_MM_REGEX.find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val wVal = WIDTH_FIELD_MM_REGEX.find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (hVal != null && wVal != null) {
                val high = maxOf(hVal, wVal)
                val low = minOf(hVal, wVal)
                val valid = if (isTablet) {
                    high in 180.0..360.0 && low in 110.0..260.0
                } else {
                    high in 110.0..205.0 && low in 50.0..105.0
                }
                if (valid) return high to low
            }
            return 0.0 to 0.0
        }

        internal fun extractCutoutFromSpecText(text: String, title: String, resolvedType: String): String? = when {
            resolvedType == DeviceSpecEntity.DEVICE_TYPE_TABLET &&
                !title.contains("ultra", ignoreCase = true) -> "bezel"
            title.contains("iphone 14 pro", ignoreCase = true) ||
                title.contains("iphone 15", ignoreCase = true) ||
                title.contains("iphone 16", ignoreCase = true) ||
                PILL_SPEC_REGEX.containsMatchIn(text) -> "pill"
            title.contains("iphone 12", ignoreCase = true) ||
                title.contains("iphone 13", ignoreCase = true) ||
                title.contains("iphone 14", ignoreCase = true) ||
                NOTCH_SPEC_REGEX.containsMatchIn(text) -> "notch"
            WATERDROP_SPEC_REGEX.containsMatchIn(text) -> "waterdrop"
            PUNCH_EXPLICIT_REGEX.containsMatchIn(text) -> "punch"
            else -> null
        }

        internal fun sanitizeDeviceSpec(spec: DeviceSpecEntity): DeviceSpecEntity {
            val safeImage = if (isTrustedDeviceImageUrl(spec.imageUrl)) spec.imageUrl else ""
            return if (safeImage != spec.imageUrl) spec.copy(imageUrl = safeImage) else spec
        }

        internal fun mergeDeviceSpecs(base: DeviceSpecEntity?, incoming: DeviceSpecEntity?): DeviceSpecEntity? {
            if (base == null) return incoming?.let(::sanitizeDeviceSpec)
            if (incoming == null) return sanitizeDeviceSpec(base)

            val baseImg = base.imageUrl.takeIf { isTrustedDeviceImageUrl(it) }.orEmpty()
            val incImg = incoming.imageUrl.takeIf { isTrustedDeviceImageUrl(it) }.orEmpty()
            val mergedImage = baseImg.ifBlank { incImg }

            val mergedVerifiedHeight = base.verifiedHeightMm ?: incoming.verifiedHeightMm
            val mergedVerifiedWidth = base.verifiedWidthMm ?: incoming.verifiedWidthMm
            val mergedHeight = if (base.hasValidDimensions()) {
                base.verifiedHeightMm?.toDouble() ?: base.heightMm
            } else {
                incoming.verifiedHeightMm?.toDouble() ?: incoming.heightMm
            }
            val mergedWidth = if (base.hasValidDimensions()) {
                base.verifiedWidthMm?.toDouble() ?: base.widthMm
            } else {
                incoming.verifiedWidthMm?.toDouble() ?: incoming.widthMm
            }

            val mergedVerifiedInches = base.verifiedInches ?: incoming.verifiedInches
            val mergedInches = (mergedVerifiedInches?.toDouble())
                ?: if (base.displayInches > 4.0) base.displayInches else incoming.displayInches

            val mergedArea = if (base.screenAreaCm2 > 0.0) base.screenAreaCm2 else incoming.screenAreaCm2
            val mergedBodyPct = if (base.bodyToScreenPct > 0.0) base.bodyToScreenPct else incoming.bodyToScreenPct
            val mergedVerifiedCurved = base.verifiedIsCurved ?: incoming.verifiedIsCurved
            val mergedCurved = mergedVerifiedCurved ?: (base.isCurved || incoming.isCurved)
            val mergedPanel = base.displayPanel?.takeIf { it.isNotBlank() }
                ?: incoming.displayPanel?.takeIf { it.isNotBlank() }
            val mergedVerifiedCutout = base.verifiedCutoutType?.takeIf { it.isNotBlank() }
                ?: incoming.verifiedCutoutType?.takeIf { it.isNotBlank() }
            val mergedLegacyCutout = mergedVerifiedCutout ?: base.cutoutType.ifBlank { incoming.cutoutType }

            val mergedGsmUrl = base.gsmArenaUrl.takeIf { it.isNotBlank() } ?: incoming.gsmArenaUrl
            val mergedBrand = base.brand.takeIf { it.isNotBlank() } ?: incoming.brand
            val mergedModel = when {
                base.model.length >= incoming.model.length && extractBrandFromModel(base.model).isNotBlank() -> base.model
                extractBrandFromModel(incoming.model).isNotBlank() -> incoming.model
                else -> base.model.ifBlank { incoming.model }
            }
            val mergedKnownAs = DeviceSpecEntity.encodeStringListJson(
                (base.knownAsList() + incoming.knownAsList()).distinct()
            )
            val resolvedType = DeviceSpecEntity.inferDeviceType(mergedModel, mergedInches, base.deviceType)

            return base.copy(
                model = mergedModel,
                brand = mergedBrand,
                deviceType = resolvedType,
                heightMm = mergedHeight,
                widthMm = mergedWidth,
                screenAreaCm2 = mergedArea,
                bodyToScreenPct = mergedBodyPct,
                displayInches = mergedInches,
                isCurved = mergedCurved,
                cutoutType = mergedLegacyCutout,
                knownAsJson = mergedKnownAs,
                imageUrl = mergedImage,
                gsmArenaUrl = mergedGsmUrl,
                lastUpdated = System.currentTimeMillis(),
                isOfflineSeed = false,
                verifiedInches = mergedVerifiedInches ?: mergedInches.takeIf { it > 4.0 }?.toFloat(),
                verifiedIsCurved = mergedVerifiedCurved,
                displayPanel = mergedPanel,
                verifiedCutoutType = mergedVerifiedCutout,
                verifiedHeightMm = mergedVerifiedHeight ?: mergedHeight.takeIf { it > 0.0 }?.toFloat(),
                verifiedWidthMm = mergedVerifiedWidth ?: mergedWidth.takeIf { it > 0.0 }?.toFloat(),
                resolution = base.resolution?.takeIf { it.isNotBlank() } ?: incoming.resolution?.takeIf { it.isNotBlank() },
                refreshRate = base.refreshRate?.takeIf { it.isNotBlank() } ?: incoming.refreshRate?.takeIf { it.isNotBlank() },
                protectionGlass = base.protectionGlass?.takeIf { it.isNotBlank() } ?: incoming.protectionGlass?.takeIf { it.isNotBlank() },
                processor = base.processor?.takeIf { it.isNotBlank() } ?: incoming.processor?.takeIf { it.isNotBlank() },
                ramStorage = base.ramStorage?.takeIf { it.isNotBlank() } ?: incoming.ramStorage?.takeIf { it.isNotBlank() },
                rearCamera = base.rearCamera?.takeIf { it.isNotBlank() } ?: incoming.rearCamera?.takeIf { it.isNotBlank() },
                frontCamera = base.frontCamera?.takeIf { it.isNotBlank() } ?: incoming.frontCamera?.takeIf { it.isNotBlank() },
                batteryCharging = base.batteryCharging?.takeIf { it.isNotBlank() } ?: incoming.batteryCharging?.takeIf { it.isNotBlank() },
                networkSupport = base.networkSupport?.takeIf { it.isNotBlank() } ?: incoming.networkSupport?.takeIf { it.isNotBlank() },
                weight = base.weight?.takeIf { it.isNotBlank() } ?: incoming.weight?.takeIf { it.isNotBlank() },
                colours = base.colours?.takeIf { it.isNotBlank() } ?: incoming.colours?.takeIf { it.isNotBlank() },
                launchDate = base.launchDate?.takeIf { it.isNotBlank() } ?: incoming.launchDate?.takeIf { it.isNotBlank() },
                indiaPrice = base.indiaPrice?.takeIf { it.isNotBlank() } ?: incoming.indiaPrice?.takeIf { it.isNotBlank() },
                dimensionsMm = base.dimensionsMm?.takeIf { it.isNotBlank() }
                    ?: incoming.dimensionsMm?.takeIf { it.isNotBlank() }
                    ?: formatDimensionsMmString(mergedHeight, mergedWidth, base.thicknessMm ?: incoming.thicknessMm),
                thicknessMm = base.thicknessMm?.takeIf { it in 4f..20f } ?: incoming.thicknessMm?.takeIf { it in 4f..20f },
                screenToBodyPct = base.screenToBodyPct?.takeIf { it.isNotBlank() }
                    ?: incoming.screenToBodyPct?.takeIf { it.isNotBlank() }
                    ?: mergedBodyPct.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f%%", it) },
                batteryMah = base.batteryMah?.takeIf { it.isNotBlank() } ?: incoming.batteryMah?.takeIf { it.isNotBlank() }
            )
        }

        internal fun formatDimensionsMmString(
            heightMm: Double,
            widthMm: Double,
            thicknessMm: Float?
        ): String? {
            if (heightMm !in 100.0..360.0 || widthMm !in 45.0..260.0) return null
            return if (thicknessMm != null && thicknessMm in 4f..20f) {
                String.format(Locale.US, "%.1f × %.1f × %.1f mm", heightMm, widthMm, thicknessMm)
            } else {
                String.format(Locale.US, "%.1f × %.1f mm", heightMm, widthMm)
            }
        }

        private fun cleanYesPrefix(raw: String): String {
            return raw.trim()
                .replace(Regex("""(?i)^yes\s*[,:-]?\s*"""), "")
                .replace(MULTI_WHITESPACE_REGEX, " ")
                .trim()
        }

        private fun extractRefreshRate(text: String): String? {
            if (text.isBlank()) return null
            val matches = REFRESH_RATE_HZ_REGEX.findAll(text)
                .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
                .distinct()
                .sortedDescending()
                .toList()
            return matches.firstOrNull()?.let { "$it Hz" }
        }

        internal fun formatCameraSummary(raw: String): String? {
            val cleaned = raw.replace(MULTI_WHITESPACE_REGEX, " ").trim()
            if (cleaned.isBlank()) return null
            val lenses = CAMERA_LENS_MP_REGEX.findAll(cleaned)
                .map { m ->
                    val mp = "${m.groupValues[1]} MP"
                    val roleRaw = m.groupValues[2].trim()
                    val role = when {
                        roleRaw.contains("telephoto", true) -> "Telephoto"
                        roleRaw.contains("periscope", true) -> "Periscope"
                        roleRaw.contains("ultra", true) -> "Ultra Wide"
                        roleRaw.contains("wide", true) -> "Wide"
                        roleRaw.contains("macro", true) -> "Macro"
                        roleRaw.contains("depth", true) -> "Depth"
                        roleRaw.isNotBlank() && roleRaw.length <= 16 -> roleRaw
                        else -> ""
                    }
                    if (role.isNotBlank()) "$mp ($role)" else mp
                }
                .toList()
            if (lenses.isNotEmpty()) {
                return lenses.distinct().take(4).joinToString(" + ")
            }
            return cleaned.take(120)
        }

        private fun buildBatteryChargingString(
            capacityText: String,
            chargingText: String
        ): String? {
            val mah = BATTERY_MAH_REGEX.find(capacityText)?.groupValues?.getOrNull(1)?.let { "$it mAh" }
            val cleanCharging = chargingText
                .replace(";", ", ")
                .replace(MULTI_WHITESPACE_REGEX, " ")
                .trim()
                .takeIf { it.isNotBlank() && !it.equals("no", true) }
            val parts = listOfNotNull(mah, cleanCharging)
            return if (parts.isNotEmpty()) parts.joinToString(", ") else null
        }

        private fun buildNetworkSupportString(text: String): String? {
            if (text.isBlank()) return null
            val has4g = Regex("""\b(?:4G|LTE)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
            val has5g = Regex("""\b5G\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
            return when {
                has4g && has5g -> "4G, 5G"
                has5g -> "5G"
                has4g -> "4G"
                else -> null
            }
        }

        private fun formatInrAmount(amount: Long): String {
            if (amount <= 0L) return ""
            val s = amount.toString()
            if (s.length <= 3) return "₹$s"
            val last3 = s.takeLast(3)
            val prefix = s.dropLast(3)
            val grouped = prefix.reversed().chunked(2).joinToString(",").reversed()
            return "₹$grouped,$last3"
        }

        private fun extractSmartprixIndiaPrice(doc: Document, fallbackCardPrice: String?): String? {
            val domPriceRaw = doc.selectFirst("div.pg-prd-pricewrap .price, .pg-prd-price .price, div.price")
                ?.text()?.trim().orEmpty()
            INR_PRICE_TEXT_REGEX.find(domPriceRaw)?.value?.replace(MULTI_WHITESPACE_REGEX, " ")
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }

            for (script in doc.select("script[type=application/ld+json]")) {
                val jsonText = script.data().trim()
                if (!jsonText.contains("Product", ignoreCase = true) || !jsonText.contains("INR", ignoreCase = true)) {
                    continue
                }
                try {
                    val obj = JSONObject(jsonText)
                    if (!obj.optString("@type").equals("Product", ignoreCase = true)) continue
                    val offers = obj.optJSONObject("offers") ?: continue
                    val currency = offers.optString("priceCurrency", "")
                    if (!currency.equals("INR", ignoreCase = true)) continue
                    val priceNum = offers.optDouble("price", 0.0).toLong()
                    if (priceNum > 0L) {
                        return formatInrAmount(priceNum)
                    }
                } catch (_: Throwable) {
                }
            }

            return fallbackCardPrice?.trim()?.takeIf { it.isNotBlank() }
        }

        fun refererForImageUrl(url: String?): String {
            val host = url?.trim()?.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT).orEmpty()
            return when {
                host == "smartprix.com" || host.endsWith(".smartprix.com") -> SMARTPRIX_BASE_URL
                host == "devicespecifications.com" || host.endsWith(".devicespecifications.com") -> DEVICESPECS_BASE_URL
                else -> GSM_BASE_URL
            }
        }

        fun userAgentForImageUrl(url: String?): String {
            val host = url?.trim()?.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT).orEmpty()
            return when {
                host == "smartprix.com" || host.endsWith(".smartprix.com") -> SMARTPRIX_USER_AGENT
                host == "devicespecifications.com" || host.endsWith(".devicespecifications.com") -> SMARTPRIX_USER_AGENT
                host == "beebom.com" || host.endsWith(".beebom.com") -> BestDealsRepository.MOBILE_USER_AGENT
                else -> GSM_USER_AGENT
            }
        }

        fun isTrustedDeviceImageUrl(url: String?): Boolean {
            val raw = url?.trim().orEmpty()
            if (!raw.startsWith("https://", ignoreCase = true)) return false
            val parsed = raw.toHttpUrlOrNull() ?: return false
            val host = parsed.host.lowercase(Locale.ROOT)
            val path = parsed.encodedPath.lowercase(Locale.ROOT)
            if (path.endsWith(".svg") || path.contains("favicon") || path.contains("/logo") || path.contains("/stores/")) return false
            return when {
                host == "fdn2.gsmarena.com" || host == "fdn.gsmarena.com" -> true
                host == "smartprix.com" || host.endsWith(".smartprix.com") -> true
                host == "www.devicespecifications.com" || host == "devicespecifications.com" ->
                    path.contains("/images/model/")
                host == "91-img.com" || host.endsWith(".91-img.com") -> true
                host == "gadgets360cdn.com" || host.endsWith(".gadgets360cdn.com") -> true
                host == "beebom.com" || host.endsWith(".beebom.com") -> true
                host == "upload.wikimedia.org" -> !path.endsWith(".svg")
                else -> false
            }
        }

        fun buildFallbackPhotoUrl(modelName: String): String = ""

        /**
         * Generates normalized fallback search candidates for GSMArena / Smartprix photo lookups:
         * - Replaces `"+"` with `" Plus "` (`Vivo Y300 Pro+` -> `Vivo Y300 Pro Plus`)
         * - Strips parentheticals like `(India)`, `(V2338)`, `(4G / 5G)`
         * - Retries without trailing `5G` / `4G` on miss
         */
        fun buildPhotoSearchCandidates(rawModel: String): List<String> {
            val out = LinkedHashSet<String>()
            val base = rawModel.trim().replace(MULTI_WHITESPACE_REGEX, " ")
            if (base.isEmpty()) return emptyList()

            val noTags = base.replace(PHOTO_PAREN_STRIP_REGEX, " ")
                .replace(PHOTO_STANDARD_SUFFIX_REGEX, " ")
                .replace(MULTI_WHITESPACE_REGEX, " ")
                .trim()
            val motorolaExpanded = if (PHOTO_MOTO_PREFIX_REGEX.containsMatchIn(noTags)) {
                "Motorola ${noTags.replace(MULTI_WHITESPACE_REGEX, " ").trim()}"
            } else {
                ""
            }
            val plusExpanded = noTags.replace("+", " Plus ")
                .replace(MULTI_WHITESPACE_REGEX, " ")
                .trim()
            val motorolaPlusExpanded = if (motorolaExpanded.isNotEmpty()) {
                motorolaExpanded.replace("+", " Plus ")
                    .replace(MULTI_WHITESPACE_REGEX, " ")
                    .trim()
            } else {
                ""
            }
            val plusNoNet = plusExpanded.replace(PHOTO_TRAILING_NET_REGEX, "").trim()
            val baseNoNet = noTags.replace(PHOTO_TRAILING_NET_REGEX, "").trim()

            // Prefer Motorola-expanded and Plus-expanded slugs for GSMArena/Smartprix while keeping display names untouched
            if (motorolaPlusExpanded.isNotEmpty() && motorolaPlusExpanded.contains("Plus")) {
                out.add(motorolaPlusExpanded)
            }
            if (motorolaExpanded.isNotEmpty()) {
                out.add(motorolaExpanded)
                out.add(motorolaExpanded.replace(PHOTO_TRAILING_NET_REGEX, "").trim())
            }
            if (base.contains('+')) {
                if (plusExpanded.isNotEmpty()) out.add(plusExpanded)
                if (plusNoNet.isNotEmpty()) out.add(plusNoNet)
                if (noTags.isNotEmpty()) out.add(noTags)
                if (baseNoNet.isNotEmpty()) out.add(baseNoNet)
            } else {
                if (noTags.isNotEmpty()) out.add(noTags)
                if (baseNoNet.isNotEmpty()) out.add(baseNoNet)
            }
            return out.filter { it.length >= 2 }.take(5)
        }

        fun buildFallbackDeviceSpec(query: String): DeviceSpecEntity {
            val cleanModel = SmartQueryEngine.normalizeCanonicalChipLabel(query)
                .ifBlank { SmartQueryEngine.formatDisplayModel(query.trim()) }
            val key = SmartQueryEngine.normalizeModelKeyForMatch(cleanModel)
                .ifBlank { SmartQueryEngine.normalizeAlphanumeric(query) }
            return DeviceSpecEntity(
                modelKey = key,
                model = cleanModel,
                brand = extractBrandFromModel(cleanModel),
                deviceType = DeviceSpecEntity.inferDeviceType(cleanModel),
                cutoutType = "",
                imageUrl = ""
            )
        }

        fun extractBrandFromModel(model: String): String {
            val lower = model.trim().lowercase(Locale.ROOT)
            return when {
                lower.startsWith("iphone") || lower.startsWith("ipad") || lower.startsWith("apple") -> "Apple"
                lower.startsWith("galaxy") || lower.startsWith("samsung") -> "Samsung"
                lower.startsWith("redmi") -> "Redmi"
                lower.startsWith("poco") -> "POCO"
                lower.startsWith("xiaomi") || lower.startsWith("mi ") -> "Xiaomi"
                lower.startsWith("iqoo") -> "iQOO"
                lower.startsWith("vivo") -> "Vivo"
                lower.startsWith("realme") -> "Realme"
                lower.startsWith("oppo") -> "OPPO"
                lower.startsWith("oneplus") -> "OnePlus"
                lower.startsWith("moto") || lower.startsWith("motorola") -> "Motorola"
                lower.startsWith("nothing") || lower.startsWith("cmf") -> "Nothing"
                lower.startsWith("tecno") -> "Tecno"
                lower.startsWith("infinix") -> "Infinix"
                lower.startsWith("itel") -> "Itel"
                lower.startsWith("honor") -> "Honor"
                lower.startsWith("huawei") || lower.startsWith("matepad") -> "Huawei"
                lower.startsWith("lenovo") || lower.startsWith("tab ") -> "Lenovo"
                lower.startsWith("pixel") || lower.startsWith("google") -> "Google"
                lower.startsWith("sony") || lower.startsWith("xperia") -> "Sony"
                lower.startsWith("surface") || lower.startsWith("microsoft") -> "Microsoft"
                lower.startsWith("lava") -> "Lava"
                lower.startsWith("nokia") || lower.startsWith("hmd") -> "Nokia"
                lower.startsWith("asus") || lower.startsWith("rog") -> "Asus"
                else -> {
                    val firstWord = model.trim().substringBefore(' ')
                    if (firstWord.length >= 3 && firstWord.none(Char::isDigit)) {
                        firstWord.replaceFirstChar { it.uppercase(Locale.ROOT) }
                    } else {
                        ""
                    }
                }
            }
        }
    }
}
