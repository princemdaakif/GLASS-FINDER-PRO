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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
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
private const val DEVICESPECS_BASE_URL = "https://www.devicespecifications.com/"
private const val PHONESDATA_BASE_URL = "https://phonesdata.com/"
private const val WIKIMEDIA_API_URL = "https://en.wikipedia.org/w/api.php"
private const val BING_IMAGES_ASYNC_URL = "https://www.bing.com/images/async"
private const val GSM_BIGPIC_BASE_URL = "https://fdn2.gsmarena.com/vv/bigpic/"
private const val GSM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val WIKIMEDIA_USER_AGENT = "GlassFinder-Android/1.0 (contact@glassfinder.app)"
private const val CASCADE_SOURCE_TIMEOUT_MS = 3_500L
private const val GSM_SEARCH_TIMEOUT_MS = 3_500L
private const val GSM_DETAIL_TIMEOUT_MS = 3_500L
private const val HEIGHT_TOLERANCE_MM = 0.20
private const val WIDTH_TOLERANCE_MM = 0.15
private const val DISPLAY_INCHES_TOLERANCE = 0.03

private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val MULTI_WHITESPACE_REGEX = Regex("""\s+""")
private val TOKEN_SPLIT_REGEX = Regex("""[\s\-/+]+""")
private val SERIES_DIGIT_SPLIT_REGEX = Regex("""^([a-zA-Z]+)(\d+.*)$""")
private val DIMENSIONS_MM_REGEX = Regex("""(\d{2,3}(?:\.\d{1,2})?)\s*[x×]\s*(\d{2,3}(?:\.\d{1,2})?)(?:\s*[x×]\s*(\d{1,2}(?:\.\d{1,2})?))?""")
private val DISPLAY_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*(?:inches|inch|["”″])""", RegexOption.IGNORE_CASE)
private val WIKI_INCH_REGEX = Regex("""(\d\.\d{1,2})\s*-?\s*inch""", RegexOption.IGNORE_CASE)
private val QUICK_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*(?:["”″]|-?\s*inch(?:es)?)""", RegexOption.IGNORE_CASE)
private val QUICK_YEAR_REGEX = Regex("""\b(202[0-6]|201[89])\b""")
private val SCREEN_AREA_CM2_REGEX = Regex("""(\d{2,3}(?:\.\d{1,2})?)\s*cm2""", RegexOption.IGNORE_CASE)
private val BODY_RATIO_PCT_REGEX = Regex("""~?\s*(\d{2}(?:\.\d{1,2})?)%\s*screen-to-body""", RegexOption.IGNORE_CASE)
private val CURVED_SPEC_REGEX = Regex("""(?i)\b(curved|3d\s+curved|2\.5d\s+curved|quad[- ]?curved|waterfall|dual[- ]?edge|edge\s+display)\b""")
private val CURVED_OR_25D_REGEX = Regex("""(?i)\b(curved|3d\s+curved|quad[- ]?curved|2\.5d|waterfall|dual[- ]?edge)\b""")
private val PILL_SPEC_REGEX = Regex("""(?i)\b(dynamic\s+island|pill[- ]?shaped|capsule\s+cutout|magic\s+capsule)\b""")
private val WATERDROP_SPEC_REGEX = Regex("""(?i)\b(waterdrop|dewdrop|teardrop|v[- ]?notch|u[- ]?notch|infinity[- ]?v|infinity[- ]?u|mini[- ]?drop)\b""")
private val NOTCH_SPEC_REGEX = Regex("""(?i)\b(wide\s+notch|face\s+id\s+notch)\b""")
private val NON_DEVICE_HREF_REGEX = Regex(
    """(?i)(news|reviews|makers|search|glossary|compare|contact|privacy|terms|tipus|deals|coverage|network-bands|rumored|piccmp|vidcmp|battery-test)""",
    RegexOption.IGNORE_CASE
)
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

    /** Fast 3500ms client for live GSMArena autocomplete search with in-memory CookieJar. */
    private val gsmSearchClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .cookieJar(inMemoryCookieJar)
            .connectTimeout(CASCADE_SOURCE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(CASCADE_SOURCE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(CASCADE_SOURCE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Dedicated 3500ms client for full GSMArena & secondary spec sources with in-memory CookieJar. */
    private val gsmDetailClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .cookieJar(inMemoryCookieJar)
            .connectTimeout(CASCADE_SOURCE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(CASCADE_SOURCE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(CASCADE_SOURCE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Caches up to 200 live autocomplete queries for instant repeat lookups. */
    private val liveSearchCache = object : LruCache<String, List<AutocompletePhoneItem>>(200) {}

    /** Caches up to 200 resolved DeviceSpecEntity records in memory for 0ms repeat hits. */
    private val specLruCache = object : LruCache<String, DeviceSpecEntity>(200) {}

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

            if (fallbackHits.size < 4) {
                val phonesDataHits = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                    searchPhonesDataCards(cleaned, limit.coerceAtMost(8))
                }.orEmpty()
                fallbackHits.addAll(phonesDataHits)
            }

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
                            displayInches = wikiSpec.displayInches,
                            heightMm = wikiSpec.heightMm,
                            widthMm = wikiSpec.widthMm,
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
                    val imgSrc = normalizeGsmUrl(rawImgCandidate)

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
     * Resolves a phone or tablet's full specification using the 5-Source Keyless Spec & Photo Cascade:
     * 0) Instant 0ms hit from in-memory LruCache or Room DeviceSpecDao when complete.
     * 1) Source 1: GSMArena (CookieJar + Chrome headers; immediate skip on 403/429)
     * 2) Source 2: DeviceSpecifications free HTML parser (3500ms timeout)
     * 3) Source 3: PhonesData free HTML parser (3500ms timeout)
     * 4) Source 4: Wikipedia / Wikimedia free JSON API (3500ms timeout, zero bot blocks)
     * 5) Source 5: Keyless Bing product photo fallback when imageUrl is still blank
     * Merges partial fields across sources so photo, display inches, profile, and dimensions hydrate cleanly.
     */
    suspend fun getDeviceSpec(
        query: String,
        preferredDetailUrl: String? = null,
        forceRefresh: Boolean = false
    ): DeviceSpecEntity? = getOrFetchDeviceSpec(query, preferredDetailUrl, forceRefresh)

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

        val normalizedFallbackImg = normalizeGsmUrl(fallbackImageUrl)
        return if (spec.imageUrl.isBlank() && normalizedFallbackImg.isNotBlank()) {
            val enriched = spec.copy(imageUrl = normalizedFallbackImg)
            withContext(Dispatchers.IO) {
                specLruCache.put(enriched.modelKey, enriched)
                dao.upsert(enriched)
            }
            prefetchImage(normalizedFallbackImg)
            enriched
        } else {
            spec
        }
    }

    private fun DeviceSpecEntity.isCompleteSpec(): Boolean =
        imageUrl.isNotBlank() && displayInches > 4.0 && hasValidDimensions()

    private fun mergeSpecs(base: DeviceSpecEntity?, incoming: DeviceSpecEntity?): DeviceSpecEntity? {
        if (base == null) return incoming
        if (incoming == null) return base

        val mergedImage = base.imageUrl.takeIf { it.isNotBlank() } ?: incoming.imageUrl
        val mergedHeight = if (base.hasValidDimensions()) base.heightMm else incoming.heightMm
        val mergedWidth = if (base.hasValidDimensions()) base.widthMm else incoming.widthMm
        val mergedInches = if (base.displayInches > 4.0) base.displayInches else incoming.displayInches
        val mergedArea = if (base.screenAreaCm2 > 0.0) base.screenAreaCm2 else incoming.screenAreaCm2
        val mergedBodyPct = if (base.bodyToScreenPct > 0.0) base.bodyToScreenPct else incoming.bodyToScreenPct
        val mergedCurved = base.isCurved || incoming.isCurved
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
            cutoutType = base.cutoutType.ifBlank { incoming.cutoutType },
            knownAsJson = mergedKnownAs,
            imageUrl = mergedImage,
            gsmArenaUrl = mergedGsmUrl,
            lastUpdated = System.currentTimeMillis(),
            isOfflineSeed = false
        )
    }

    suspend fun getOrFetchDeviceSpec(
        query: String,
        preferredDetailUrl: String? = null,
        forceRefresh: Boolean = false
    ): DeviceSpecEntity? = withContext(Dispatchers.IO) {
        purgeLegacyOfflineSeedsOnce()
        val norm = SmartQueryEngine.normalizeQueryForAi(query)
        val cleanModel = norm.coreQuery.ifBlank { query.trim() }
        val targetKey = SmartQueryEngine.normalizeModelKeyForMatch(cleanModel)
        if (targetKey.length < 2) return@withContext null

        val normalizedPreferredUrl = preferredDetailUrl?.takeIf { it.isNotBlank() }?.let(::normalizeGsmUrl)

        // 0. Check 0ms in-memory LruCache & Room DeviceSpecDao first
        val memHit = if (!forceRefresh) specLruCache.get(targetKey) else null
        if (memHit != null && memHit.isCompleteSpec()) {
            prefetchImage(memHit.imageUrl)
            return@withContext memHit
        }

        val cached = findBestLocalSpec(cleanModel, targetKey)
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

        var accumulated: DeviceSpecEntity? = cached
        val gsmBlocked = AtomicBoolean(false)

        // SOURCE 1: GSMArena with CookieJar (3500ms timeout, instant skip on 403/429)
        val gsmSpec = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
            fetchSpecFromGsmArenaSource(
                cleanModel = cleanModel,
                preferredDetailUrl = normalizedPreferredUrl,
                cached = cached,
                gsmBlocked = gsmBlocked
            )
        }
        accumulated = mergeSpecs(accumulated, gsmSpec)

        // SOURCE 2: DeviceSpecifications Free HTML Parser (3500ms timeout)
        if (accumulated == null || !accumulated.isCompleteSpec()) {
            val deviceSpecsHit = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                fetchSpecFromDeviceSpecifications(cleanModel, accumulated)
            }
            accumulated = mergeSpecs(accumulated, deviceSpecsHit)
        }

        // SOURCE 3: PhonesData Free HTML Parser (3500ms timeout)
        if (accumulated == null || !accumulated.isCompleteSpec()) {
            val phonesDataHit = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                fetchSpecFromPhonesData(cleanModel, accumulated)
            }
            accumulated = mergeSpecs(accumulated, phonesDataHit)
        }

        // SOURCE 4: Wikipedia / Wikimedia Official Free JSON API (3500ms timeout, zero bot blocks)
        if (accumulated == null || accumulated.imageUrl.isBlank() || accumulated.displayInches <= 4.0) {
            val wikiHit = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                fetchSpecFromWikipedia(cleanModel)
            }
            accumulated = mergeSpecs(accumulated, wikiHit)
        }

        // SOURCE 5: Keyless Bing Product Photo Fallback (if imageUrl is still blank after Sources 1–4)
        if (accumulated == null || accumulated.imageUrl.isBlank()) {
            val photoBrand = accumulated?.brand?.takeIf { it.isNotBlank() } ?: extractBrandFromModel(cleanModel)
            val photoModel = accumulated?.model?.takeIf { it.isNotBlank() } ?: cleanModel
            val bingPhotoUrl = withTimeoutOrNull(CASCADE_SOURCE_TIMEOUT_MS) {
                fetchBingOfficialPhonePhoto(brand = photoBrand, model = photoModel)
            }
            if (!bingPhotoUrl.isNullOrBlank()) {
                val baseSpec = accumulated ?: DeviceSpecEntity(
                    modelKey = targetKey,
                    model = photoModel,
                    brand = photoBrand,
                    deviceType = DeviceSpecEntity.inferDeviceType(photoModel)
                )
                accumulated = baseSpec.copy(
                    imageUrl = bingPhotoUrl,
                    lastUpdated = System.currentTimeMillis(),
                    isOfflineSeed = false
                )
            }
        }

        val resolved = accumulated
        if (resolved != null) {
            val withHistoryVotes = if (cached != null && cached.modelKey == resolved.modelKey) {
                resolved.copy(
                    fitYesCount = cached.fitYesCount,
                    fitNoCount = cached.fitNoCount,
                    excludedModelsJson = cached.excludedModelsJson
                )
            } else {
                resolved
            }
            specLruCache.put(targetKey, withHistoryVotes)
            specLruCache.put(withHistoryVotes.modelKey, withHistoryVotes)
            dao.upsert(withHistoryVotes)
            if (withHistoryVotes.imageUrl.isNotBlank()) {
                prefetchImage(withHistoryVotes.imageUrl)
            }
            return@withContext withHistoryVotes
        }

        cached?.also {
            specLruCache.put(targetKey, it)
            if (it.imageUrl.isNotBlank()) prefetchImage(it.imageUrl)
        }
    }

    private suspend fun fetchSpecFromGsmArenaSource(
        cleanModel: String,
        preferredDetailUrl: String?,
        cached: DeviceSpecEntity?,
        gsmBlocked: AtomicBoolean
    ): DeviceSpecEntity? {
        val directUrl = preferredDetailUrl
            ?: cached?.gsmArenaUrl?.takeIf { it.isNotBlank() }?.let(::normalizeGsmUrl)
        if (!directUrl.isNullOrBlank()) {
            val scraped = scrapeDeviceSpecPage(directUrl, cached, gsmBlocked)
            if (scraped != null) return scraped
            if (gsmBlocked.get()) return null
        }

        val resolvedItem = resolveBestGsmArenaItem(cleanModel, gsmBlocked) ?: return null
        val readySpec = resolvedItem.cachedSpec
        if (readySpec != null && (readySpec.hasValidDimensions() || readySpec.imageUrl.isNotBlank())) {
            return readySpec
        }

        val url = resolvedItem.gsmArenaUrl.takeIf { it.isNotBlank() }
        val scraped = if (url != null && !url.equals(directUrl, ignoreCase = true) && !gsmBlocked.get()) {
            scrapeDeviceSpecPage(url, cached, gsmBlocked)
        } else {
            null
        }
        return scraped?.let { spec ->
            if (spec.imageUrl.isBlank() && resolvedItem.imageUrl.isNotBlank()) {
                spec.copy(imageUrl = resolvedItem.imageUrl)
            } else {
                spec
            }
        } ?: resolvedItem.takeIf { it.imageUrl.isNotBlank() || it.displayInches > 4.0 }?.let { hit ->
            DeviceSpecEntity(
                modelKey = hit.modelKey,
                model = hit.model,
                brand = hit.brand.ifBlank { extractBrandFromModel(hit.model) },
                deviceType = hit.deviceType,
                heightMm = hit.heightMm,
                widthMm = hit.widthMm,
                displayInches = hit.displayInches,
                imageUrl = hit.imageUrl,
                gsmArenaUrl = hit.gsmArenaUrl,
                lastUpdated = System.currentTimeMillis(),
                isOfflineSeed = false
            )
        }
    }

    /**
     * Source 2: DeviceSpecifications.com free HTML parser (model-finder + index.php?action=search fallback).
     * Extracts model image (`img[src*="/images/model/"]`), screen inches, Flat/2.5D/Curved profile,
     * and exact Height × Width mm dimensions (normalized from Width × Height × Thickness).
     */
    private suspend fun searchDeviceSpecificationsCards(query: String, limit: Int): List<AutocompletePhoneItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrls = listOf(
            "${DEVICESPECS_BASE_URL}en/model-finder?search=$encoded",
            "${DEVICESPECS_BASE_URL}index.php?sLanguage=en&action=search&search=$encoded"
        )
        for (url in searchUrls) {
            currentCoroutineContext().ensureActive()
            val doc = fetchHtmlDocument(url, referer = DEVICESPECS_BASE_URL) ?: continue
            val cards = parseDeviceSpecificationsList(doc, limit)
            if (cards.isNotEmpty()) return cards
        }
        return emptyList()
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
            val imgUrl = normalizeAbsoluteUrl(rawImg, DEVICESPECS_BASE_URL)

            val briefText = cardEl.select(".model-brief-facts").text().ifBlank { cardEl.text() }
            val inches = DISPLAY_INCHES_REGEX.find(briefText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
            val (hMm, wMm) = extractNormalizedBodyDimensions(briefText, isTablet = inches >= 7.8)
            val isCurved = CURVED_OR_25D_REGEX.containsMatchIn(briefText)

            val devType = DeviceSpecEntity.inferDeviceType(title, inches)
            val cachedSpec = DeviceSpecEntity(
                modelKey = key,
                model = title,
                brand = extractBrandFromModel(title),
                deviceType = devType,
                heightMm = hMm,
                widthMm = wMm,
                displayInches = inches,
                isCurved = isCurved,
                imageUrl = imgUrl,
                gsmArenaUrl = ""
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
        partialSpec: DeviceSpecEntity?
    ): DeviceSpecEntity? {
        val candidates = searchDeviceSpecificationsCards(query, limit = 8)
        if (candidates.isEmpty()) return null
        val best = selectBestMatchingAutocompleteItem(query, candidates) ?: return null

        val detailUrl = best.gsmArenaUrl.takeIf { it.contains("devicespecifications.com", ignoreCase = true) }
        val doc = detailUrl?.let { fetchHtmlDocument(it, referer = DEVICESPECS_BASE_URL) }
        if (doc == null) {
            return best.cachedSpec ?: DeviceSpecEntity(
                modelKey = best.modelKey,
                model = best.model,
                brand = best.brand,
                deviceType = best.deviceType,
                heightMm = best.heightMm,
                widthMm = best.widthMm,
                displayInches = best.displayInches,
                imageUrl = best.imageUrl
            )
        }

        val pageTitle = doc.selectFirst("header h1, h1")?.text()?.trim()
            ?.replace(Regex("""(?i)\s*[-–|]\s*specifications.*$"""), "")
            ?.trim()
            ?.ifBlank { best.model }
            ?: best.model

        val imgEl = doc.selectFirst("img[src*=/images/model/], img[data-src*=/images/model/], #model-brief-specifications img")
        val rawImg = imgEl?.absUrl("src")?.trim().orEmpty()
            .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
            .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
            .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
            .ifBlank { best.imageUrl }
        val imgUrl = normalizeAbsoluteUrl(rawImg, DEVICESPECS_BASE_URL)

        val briefAndTables = buildString {
            append(doc.select(".model-brief-facts").text())
            append(' ')
            append(doc.select("table.model-information-table").text())
        }
        val inches = DISPLAY_INCHES_REGEX.find(briefAndTables)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: best.displayInches
        val isTablet = DeviceSpecEntity.inferDeviceType(pageTitle, inches, partialSpec?.deviceType) ==
            DeviceSpecEntity.DEVICE_TYPE_TABLET
        val (hMm, wMm) = extractNormalizedBodyDimensions(briefAndTables, isTablet)
        val finalH = if (hMm > 0.0) hMm else best.heightMm
        val finalW = if (wMm > 0.0) wMm else best.widthMm
        val isCurved = CURVED_OR_25D_REGEX.containsMatchIn(briefAndTables)

        return DeviceSpecEntity(
            modelKey = SmartQueryEngine.normalizeModelKeyForMatch(pageTitle).ifBlank { best.modelKey },
            model = pageTitle,
            brand = extractBrandFromModel(pageTitle).ifBlank { best.brand },
            deviceType = if (isTablet) DeviceSpecEntity.DEVICE_TYPE_TABLET else DeviceSpecEntity.DEVICE_TYPE_PHONE,
            heightMm = finalH,
            widthMm = finalW,
            displayInches = inches,
            isCurved = isCurved,
            imageUrl = imgUrl,
            gsmArenaUrl = "",
            lastUpdated = System.currentTimeMillis(),
            isOfflineSeed = false
        )
    }

    /**
     * Source 3: PhonesData.com free HTML parser (`phonesdata.com/en/smartphones/?q=...`).
     */
    private suspend fun searchPhonesDataCards(query: String, limit: Int): List<AutocompletePhoneItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "${PHONESDATA_BASE_URL}en/smartphones/?q=$encoded"
        val doc = fetchHtmlDocument(url, referer = PHONESDATA_BASE_URL) ?: return emptyList()

        val items = ArrayList<AutocompletePhoneItem>(limit)
        val seen = HashSet<String>()
        val anchors = doc.select("a[href*=/en/smartphones/], .phone-card a, .device-card a, .product-item a")
        for (a in anchors) {
            val href = a.attr("href").trim()
            if (href.isBlank() || href.contains("?q=")) continue
            val detailUrl = normalizeAbsoluteUrl(href, PHONESDATA_BASE_URL)
            val card = a.closest("div.card, div.phone-item, div.device-item, li") ?: a.parent() ?: a
            val title = a.selectFirst("h2, h3, h4, .title, .name")?.text()?.trim()
                ?.ifBlank { card.selectFirst("h2, h3, h4, .title, .name")?.text()?.trim().orEmpty() }
                ?.ifBlank { a.text().trim() }
                .orEmpty()
                .replace(MULTI_WHITESPACE_REGEX, " ")
            if (title.length < 2) continue

            val key = SmartQueryEngine.normalizeModelKeyForMatch(title)
            if (key.length < 2 || !seen.add(key)) continue

            val imgEl = card.selectFirst("img")
            val rawImg = imgEl?.absUrl("src")?.trim().orEmpty()
                .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
                .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
                .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
            val imgUrl = normalizeAbsoluteUrl(rawImg, PHONESDATA_BASE_URL)
                .takeIf { it.isNotBlank() && !it.contains("logo", ignoreCase = true) }
                .orEmpty()

            val cardText = card.text()
            val inches = DISPLAY_INCHES_REGEX.find(cardText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
            val (hMm, wMm) = extractNormalizedBodyDimensions(cardText, isTablet = inches >= 7.8)
            val devType = DeviceSpecEntity.inferDeviceType(title, inches)

            items.add(
                AutocompletePhoneItem(
                    modelKey = key,
                    model = title,
                    brand = extractBrandFromModel(title),
                    imageUrl = imgUrl,
                    gsmArenaUrl = detailUrl,
                    deviceType = devType,
                    displayInches = inches,
                    heightMm = hMm,
                    widthMm = wMm,
                    isCached = false
                )
            )
            if (items.size >= limit) break
        }
        return items
    }

    private suspend fun fetchSpecFromPhonesData(
        query: String,
        partialSpec: DeviceSpecEntity?
    ): DeviceSpecEntity? {
        val candidates = searchPhonesDataCards(query, limit = 6)
        if (candidates.isEmpty()) return null
        val best = selectBestMatchingAutocompleteItem(query, candidates) ?: return null

        val detailUrl = best.gsmArenaUrl.takeIf { it.contains("phonesdata.com", ignoreCase = true) }
        val doc = detailUrl?.let { fetchHtmlDocument(it, referer = PHONESDATA_BASE_URL) }
        if (doc == null) {
            return DeviceSpecEntity(
                modelKey = best.modelKey,
                model = best.model,
                brand = best.brand,
                deviceType = best.deviceType,
                heightMm = best.heightMm,
                widthMm = best.widthMm,
                displayInches = best.displayInches,
                imageUrl = best.imageUrl
            )
        }

        val pageTitle = doc.selectFirst("h1")?.text()?.trim()
            ?.replace(Regex("""(?i)\s*(?:specifications|specs).*$"""), "")
            ?.trim()
            ?.ifBlank { best.model }
            ?: best.model

        val imgEl = doc.selectFirst(".phone-image img, .device-image img, .specs-photo img, main img, article img")
        val ogImg = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim().orEmpty()
        val rawImg = imgEl?.absUrl("src")?.trim().orEmpty()
            .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
            .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
            .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
            .ifBlank { ogImg }
            .ifBlank { best.imageUrl }
        val imgUrl = normalizeAbsoluteUrl(rawImg, PHONESDATA_BASE_URL)
            .takeIf { !it.contains("logo", ignoreCase = true) }
            .orEmpty()

        val bodyText = doc.select("table, .specs-list, .spec-table, main").text().ifBlank { doc.body().text() }
        val inches = DISPLAY_INCHES_REGEX.find(bodyText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: best.displayInches
        val isTablet = DeviceSpecEntity.inferDeviceType(pageTitle, inches, partialSpec?.deviceType) ==
            DeviceSpecEntity.DEVICE_TYPE_TABLET
        val (hMm, wMm) = extractNormalizedBodyDimensions(bodyText, isTablet)
        val isCurved = CURVED_OR_25D_REGEX.containsMatchIn(bodyText)

        return DeviceSpecEntity(
            modelKey = SmartQueryEngine.normalizeModelKeyForMatch(pageTitle).ifBlank { best.modelKey },
            model = pageTitle,
            brand = extractBrandFromModel(pageTitle).ifBlank { best.brand },
            deviceType = if (isTablet) DeviceSpecEntity.DEVICE_TYPE_TABLET else DeviceSpecEntity.DEVICE_TYPE_PHONE,
            heightMm = if (hMm > 0.0) hMm else best.heightMm,
            widthMm = if (wMm > 0.0) wMm else best.widthMm,
            displayInches = inches,
            isCurved = isCurved,
            imageUrl = imgUrl,
            lastUpdated = System.currentTimeMillis(),
            isOfflineSeed = false
        )
    }

    /**
     * Source 4: Wikipedia / Wikimedia Official Free JSON API (`en.wikipedia.org/w/api.php`) — zero bot blocks.
     * Extracts high-res `thumbnail.source`, display diagonal (`(\d\.\d{1,2})\s*-?\s*inch`), and `curved` vs `flat`.
     */
    private fun fetchSpecFromWikipedia(query: String): DeviceSpecEntity? {
        return try {
            val encoded = URLEncoder.encode("$query smartphone", "UTF-8")
            val apiUrl =
                "$WIKIMEDIA_API_URL?action=query&generator=search&gsrsearch=$encoded&gsrlimit=3" +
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
                var bestCurved = false
                var bestScore = 0.0

                while (keys.hasNext()) {
                    val page = pagesObj.optJSONObject(keys.next()) ?: continue
                    val title = page.optString("title", "").trim()
                    if (title.isBlank()) continue
                    if (SmartQueryEngine.hasTierOrScreenConflict(query, title)) continue

                    val score = SmartQueryEngine.fuzzyScore(query, title)
                    val thumb = normalizeAbsoluteUrl(
                        page.optJSONObject("thumbnail")?.optString("source", "").orEmpty(),
                        "https://upload.wikimedia.org/"
                    )
                    val extract = page.optString("extract", "")
                    val inches = WIKI_INCH_REGEX.find(extract)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                        ?: DISPLAY_INCHES_REGEX.find(extract)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                        ?: 0.0
                    val isCurved = CURVED_OR_25D_REGEX.containsMatchIn(extract)

                    val effectiveScore = score + (if (thumb.isNotBlank()) 0.10 else 0.0)
                    if (score >= 0.42 && effectiveScore > bestScore) {
                        bestScore = effectiveScore
                        bestTitle = title
                        bestThumb = thumb
                        bestInches = inches
                        bestCurved = isCurved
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
                    isCurved = bestCurved,
                    imageUrl = bestThumb,
                    lastUpdated = System.currentTimeMillis(),
                    isOfflineSeed = false
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "Wikipedia cascade lookup skipped ($query): ${t.message}")
            null
        }
    }

    /**
     * Source 5: Keyless Product Photo Fallback when Sources 1–4 lack an image URL.
     * Parses the first valid HTTPS product photo (`murl` / `turl`) from Bing Images Async `.iusc` metadata.
     */
    private fun fetchBingOfficialPhonePhoto(brand: String, model: String): String? {
        return try {
            val cleanQuery = listOf(brand, model)
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .joinToString(" ")
                .trim()
                .ifBlank { model }
            val encoded = URLEncoder.encode("$cleanQuery official smartphone", "UTF-8")
            val url = "$BING_IMAGES_ASYNC_URL?q=$encoded&first=0&count=3"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", "https://www.bing.com/")
                .build()

            gsmDetailClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null
                val doc = Jsoup.parse(html)

                for (el in doc.select("a.iusc, .iusc")) {
                    val mJson = el.attr("m").trim()
                    if (mJson.isNotBlank()) {
                        try {
                            val obj = JSONObject(mJson)
                            val murl = normalizeAbsoluteUrl(obj.optString("murl", ""), "https://www.bing.com/")
                            val turl = normalizeAbsoluteUrl(obj.optString("turl", ""), "https://www.bing.com/")
                            val chosen = listOf(murl, turl).firstOrNull { candidate ->
                                candidate.startsWith("https://", ignoreCase = true) &&
                                    !candidate.contains(".svg", ignoreCase = true) &&
                                    !candidate.contains("favicon", ignoreCase = true)
                            }
                            if (!chosen.isNullOrBlank()) return chosen
                        } catch (_: Throwable) {
                        }
                    }
                }

                // Fallback direct <img> thumbnail inside Bing async result container
                for (img in doc.select("img.mimg, .mimg")) {
                    val src = normalizeAbsoluteUrl(
                        img.attr("src").ifBlank { img.attr("data-src") },
                        "https://www.bing.com/"
                    )
                    if (src.startsWith("https://", ignoreCase = true) &&
                        !src.startsWith("https://www.bing.com/rp/", ignoreCase = true)
                    ) {
                        return src
                    }
                }
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "Bing photo fallback skipped ($model): ${t.message}")
            null
        }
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

    private fun extractNormalizedBodyDimensions(text: String, isTablet: Boolean): Pair<Double, Double> {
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
        val hVal = Regex("""(?i)\bheight\b[^0-9]{0,20}(\d{2,3}(?:\.\d{1,2})?)\s*mm""").find(text)
            ?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val wVal = Regex("""(?i)\bwidth\b[^0-9]{0,20}(\d{2,3}(?:\.\d{1,2})?)\s*mm""").find(text)
            ?.groupValues?.getOrNull(1)?.toDoubleOrNull()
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

    suspend fun findBestLocalSpec(query: String, precomputedKey: String? = null): DeviceSpecEntity? =
        withContext(Dispatchers.IO) {
            purgeLegacyOfflineSeedsOnce()
            val key = precomputedKey ?: SmartQueryEngine.normalizeModelKeyForMatch(query)
            if (key.length < 2) return@withContext null
            specLruCache.get(key)?.let { return@withContext it }
            dao.getByKey(key)?.let {
                specLruCache.put(key, it)
                return@withContext it
            }

            val candidates = dao.searchDevices(query = query.trim(), compactKey = key, limit = 10)
            if (candidates.isEmpty()) return@withContext null

            candidates.firstOrNull { cand ->
                cand.knownAsList().any { SmartQueryEngine.normalizeModelKeyForMatch(it) == key }
            }?.let { return@withContext it }

            val best = candidates.maxByOrNull { SmartQueryEngine.fuzzyScore(query, it.model) } ?: return@withContext null
            val score = SmartQueryEngine.fuzzyScore(query, best.model)
            val conflict = SmartQueryEngine.hasTierOrScreenConflict(query, best.model)
            if (score >= 0.86 && !conflict) best else null
        }

    /**
     * Resolves the closest matching GSMArena search hit for BOTH full Brand+Model queries
     * (`"Vivo Y04"`) and bare model-code queries (`"Y04"` -> `"vivo Y04"` over `"vivo Y04s"`).
     */
    private suspend fun resolveBestGsmArenaItem(
        query: String,
        gsmBlocked: AtomicBoolean
    ): AutocompletePhoneItem? {
        if (gsmBlocked.get()) return null
        val cleaned = SmartQueryEngine.normalizeQueryForAi(query).coreQuery.ifBlank { query.trim() }
        val progressive = buildProgressiveQueries(cleaned)
        var hits: List<AutocompletePhoneItem> = emptyList()
        for (cand in progressive) {
            currentCoroutineContext().ensureActive()
            if (gsmBlocked.get()) return null
            hits = raceLiveGsmEndpoints(cand, limit = 12, gsmBlocked = gsmBlocked)
            if (hits.isNotEmpty() || gsmBlocked.get()) break
        }
        return selectBestMatchingAutocompleteItem(query, hits)
    }

    private fun selectBestMatchingAutocompleteItem(
        query: String,
        hits: List<AutocompletePhoneItem>
    ): AutocompletePhoneItem? {
        if (hits.isEmpty()) return null
        val targetKey = SmartQueryEngine.normalizeModelKeyForMatch(query)
        val noBrandQuery = SmartQueryEngine.stripBrand(query).ifBlank { query }
        val noBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(noBrandQuery)

        // 1. Exact full key match
        hits.firstOrNull { it.modelKey == targetKey }?.let { return it }

        // 2. Exact brand-stripped match ("Y04" -> "vivo Y04", never "vivo Y04s")
        val exactNoBrandHits = hits.filter { hit ->
            val hitNoBrandKey = SmartQueryEngine.normalizeModelKeyForMatch(SmartQueryEngine.stripBrand(hit.model))
            noBrandKey.length >= 2 && hitNoBrandKey == noBrandKey
        }
        if (exactNoBrandHits.isNotEmpty()) {
            return exactNoBrandHits.minByOrNull { it.model.length } ?: exactNoBrandHits.first()
        }

        // 3. Conflict-free fuzzy scoring using both full query and brand-stripped model token
        val nonConflicting = hits.filterNot { SmartQueryEngine.hasTierOrScreenConflict(query, it.model) }
        val pool = if (nonConflicting.isNotEmpty()) nonConflicting else hits

        val ranked = pool.maxByOrNull { hit ->
            val hitNoBrand = SmartQueryEngine.stripBrand(hit.model).ifBlank { hit.model }
            val fullScore = SmartQueryEngine.fuzzyScore(query, hit.model)
            val strippedScore = SmartQueryEngine.fuzzyScore(noBrandQuery, hitNoBrand)
            maxOf(fullScore, strippedScore * 0.96)
        } ?: return null

        val bestNoBrand = SmartQueryEngine.stripBrand(ranked.model).ifBlank { ranked.model }
        val bestFullScore = SmartQueryEngine.fuzzyScore(query, ranked.model)
        val bestStrippedScore = SmartQueryEngine.fuzzyScore(noBrandQuery, bestNoBrand)
        return if (bestFullScore >= 0.48 || bestStrippedScore >= 0.72) ranked else null
    }

    private fun scrapeDeviceSpecPage(
        detailUrl: String,
        fallback: DeviceSpecEntity?,
        gsmBlocked: AtomicBoolean? = null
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
                    Log.w(GSM_TAG, "GSMArena HTTP ${resp.code} on $normalizedUrl — skipping immediately to Source 2")
                    return null
                }
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null

                val finalUrl = normalizeGsmUrl(resp.request.url.toString()).ifBlank { normalizedUrl }
                val doc = Jsoup.parse(html, finalUrl)
                parseDeviceSpecDocument(doc, finalUrl, fallback)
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
        fallback: DeviceSpecEntity?
    ): DeviceSpecEntity? {
        val title = doc.selectFirst("h1.specs-phone-name-title")?.text()?.trim()
            ?.ifBlank { fallback?.model.orEmpty() }
            ?: fallback?.model.orEmpty()
        if (title.isBlank()) return null

        val imgEl = doc.selectFirst(".specs-photo-main img")
            ?: doc.selectFirst(".specs-photo-main a img")
        val ogImage = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim().orEmpty()
        val rawImgSrc = imgEl?.absUrl("src")?.trim().orEmpty()
            .ifBlank { imgEl?.attr("src")?.trim().orEmpty() }
            .ifBlank { imgEl?.absUrl("data-src")?.trim().orEmpty() }
            .ifBlank { imgEl?.attr("data-src")?.trim().orEmpty() }
            .ifBlank { ogImage }
            .ifBlank { fallback?.imageUrl.orEmpty() }
        val imgSrc = normalizeGsmUrl(rawImgSrc)

        val dimensionsText = doc.selectFirst("td[data-spec=dimensions], [data-spec=dimensions]")?.text().orEmpty()
        val displaySizeText = doc.selectFirst("td[data-spec=displaysize], [data-spec=displaysize]")?.text().orEmpty()
        val displayTypeText = doc.selectFirst("td[data-spec=displaytype], [data-spec=displaytype]")?.text().orEmpty()
        val modelsSpecText = doc.selectFirst("td[data-spec=models], [data-spec=models]")?.text().orEmpty()
        val bodyAndMiscText = "$displayTypeText $displaySizeText ${doc.select("td.nfo").text()}"

        val dimMatch = DIMENSIONS_MM_REGEX.find(dimensionsText)
        val heightMm = dimMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: (fallback?.heightMm ?: 0.0)
        val widthMm = dimMatch?.groupValues?.getOrNull(2)?.toDoubleOrNull() ?: (fallback?.widthMm ?: 0.0)
        val displayInches = DISPLAY_INCHES_REGEX.find(displaySizeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: (fallback?.displayInches ?: 0.0)
        val screenAreaCm2 = SCREEN_AREA_CM2_REGEX.find(displaySizeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: (fallback?.screenAreaCm2 ?: 0.0)
        val bodyPct = BODY_RATIO_PCT_REGEX.find(displaySizeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: (fallback?.bodyToScreenPct ?: 0.0)

        val resolvedType = DeviceSpecEntity.inferDeviceType(title, displayInches, fallback?.deviceType)
        val isCurved = CURVED_SPEC_REGEX.containsMatchIn(bodyAndMiscText) || (fallback?.isCurved == true)
        val cutoutType = when {
            resolvedType == DeviceSpecEntity.DEVICE_TYPE_TABLET &&
                !title.contains("ultra", ignoreCase = true) -> "bezel"
            title.contains("iphone 14 pro", ignoreCase = true) ||
                title.contains("iphone 15", ignoreCase = true) ||
                title.contains("iphone 16", ignoreCase = true) ||
                PILL_SPEC_REGEX.containsMatchIn(bodyAndMiscText) -> "pill"
            title.contains("iphone 12", ignoreCase = true) ||
                title.contains("iphone 13", ignoreCase = true) ||
                title.contains("iphone 14", ignoreCase = true) ||
                NOTCH_SPEC_REGEX.containsMatchIn(bodyAndMiscText) -> "notch"
            WATERDROP_SPEC_REGEX.containsMatchIn(bodyAndMiscText) -> "waterdrop"
            else -> fallback?.cutoutType ?: if (resolvedType == DeviceSpecEntity.DEVICE_TYPE_TABLET) "bezel" else "punch"
        }

        // Extract official "Versions", "Models", and "Also known as" rebrands
        val knownAs = LinkedHashSet<String>()
        fallback?.knownAsList()?.forEach { knownAs.add(it) }
        val commentAndRowsText = buildString {
            append(doc.selectFirst("p[data-spec=comment]")?.text().orEmpty())
            append(' ')
            for (tr in doc.select("tr")) {
                val ttl = tr.selectFirst("td.ttl")?.text()?.lowercase(Locale.ROOT).orEmpty()
                if (ttl.contains("known as") || ttl.contains("versions") || ttl.contains("models")) {
                    append(tr.selectFirst("td.nfo")?.text().orEmpty())
                    append(". ")
                }
            }
            if (modelsSpecText.isNotBlank()) {
                append(modelsSpecText)
            }
        }
        parseKnownAsAliases(commentAndRowsText, title).forEach { knownAs.add(it) }

        val key = SmartQueryEngine.normalizeModelKeyForMatch(title)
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
            isCurved = isCurved,
            cutoutType = cutoutType,
            knownAsJson = DeviceSpecEntity.encodeStringListJson(knownAs),
            imageUrl = imgSrc,
            gsmArenaUrl = normalizeGsmUrl(detailUrl),
            lastUpdated = System.currentTimeMillis(),
            isOfflineSeed = false
        )
    }

    private fun parseKnownAsAliases(text: String, primaryModel: String): List<String> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<String>()
        val knownRegex = Regex("""(?i)(?:also\s+known\s+as|known\s+as|rebranded\s+as|sold\s+as)\s+([^.;()]+)""")
        for (match in knownRegex.findAll(text)) {
            val segment = match.groupValues[1]
            segment.split(Regex("""\s*(?:,|/|;|\band\b|\bor\b)\s*""", RegexOption.IGNORE_CASE))
                .map { it.trim().replace(Regex("""(?i)\s+in\s+[a-z\s]+$"""), "").trim() }
                .filter { it.length in 4..40 && !it.equals(primaryModel, ignoreCase = true) && it.any(Char::isDigit) }
                .forEach { out.add(it) }
        }
        return out
    }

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
                .addHeader("User-Agent", GSM_USER_AGENT)
                .addHeader("Referer", GSM_BASE_URL)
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

    companion object {
        @Volatile
        private var instance: GsmArenaRepository? = null

        fun getInstance(context: Context): GsmArenaRepository {
            return instance ?: synchronized(this) {
                instance ?: GsmArenaRepository(context.applicationContext).also { instance = it }
            }
        }

        fun buildFallbackPhotoUrl(modelName: String): String {
            val canonical = SmartQueryEngine.normalizeCanonicalChipLabel(modelName)
                .ifBlank { modelName.trim() }
            if (canonical.length < 2) return ""
            var lower = canonical.lowercase(Locale.ROOT)
            lower = when {
                lower.startsWith("iphone ") -> "apple-$lower"
                lower.startsWith("ipad ") -> "apple-$lower"
                lower.startsWith("galaxy ") -> "samsung-$lower"
                lower.startsWith("redmi ") -> "xiaomi-$lower"
                lower.startsWith("poco ") -> "xiaomi-$lower"
                lower.startsWith("iqoo ") -> "vivo-$lower"
                lower.startsWith("pixel ") -> "google-$lower"
                lower.startsWith("moto ") -> "motorola-$lower"
                lower.startsWith("xperia ") -> "sony-$lower"
                else -> lower
            }
            val slug = lower
                .replace("+", "-plus")
                .replace(Regex("""[^a-z0-9]+"""), "-")
                .trim('-')
            if (slug.length < 3) return ""
            return "$GSM_BIGPIC_BASE_URL$slug.jpg"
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
                imageUrl = buildFallbackPhotoUrl(cleanModel)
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
