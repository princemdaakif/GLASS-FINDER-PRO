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
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

private const val GSM_TAG = "GsmArenaRepository"
private const val GSM_BASE_URL = "https://www.gsmarena.com/"
private const val GSM_BIGPIC_BASE_URL = "https://fdn2.gsmarena.com/vv/bigpic/"
private const val GSM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val GSM_SEARCH_TIMEOUT_MS = 4_500L
private const val GSM_DETAIL_TIMEOUT_MS = 6_000L
private const val HEIGHT_TOLERANCE_MM = 0.20
private const val WIDTH_TOLERANCE_MM = 0.15
private const val DISPLAY_INCHES_TOLERANCE = 0.03
private const val ONLINE_AI_DISPLAY_TOLERANCE = 0.04
private const val ONLINE_AI_DIM_TOLERANCE_MM = 0.25

private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val MULTI_WHITESPACE_REGEX = Regex("""\s+""")
private val TOKEN_SPLIT_REGEX = Regex("""[\s\-/+]+""")
private val SERIES_DIGIT_SPLIT_REGEX = Regex("""^([a-zA-Z]+)(\d+.*)$""")
private val DIMENSIONS_MM_REGEX = Regex("""(\d{2,3}(?:\.\d{1,2})?)\s*[x×]\s*(\d{2,3}(?:\.\d{1,2})?)""")
private val DISPLAY_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*(?:inches|inch|["”″])""", RegexOption.IGNORE_CASE)
private val QUICK_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*(?:["”″]|-?\s*inch(?:es)?)""", RegexOption.IGNORE_CASE)
private val QUICK_YEAR_REGEX = Regex("""\b(202[0-6]|201[89])\b""")
private val SCREEN_AREA_CM2_REGEX = Regex("""(\d{2,3}(?:\.\d{1,2})?)\s*cm2""", RegexOption.IGNORE_CASE)
private val BODY_RATIO_PCT_REGEX = Regex("""~?\s*(\d{2}(?:\.\d{1,2})?)%\s*screen-to-body""", RegexOption.IGNORE_CASE)
private val CURVED_SPEC_REGEX = Regex("""(?i)\b(curved|3d\s+curved|quad[- ]?curved|waterfall|dual[- ]?edge|edge\s+display)\b""")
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

    /** Fast 2500ms client for live GSMArena autocomplete search. */
    private val gsmSearchClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .connectTimeout(GSM_SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(GSM_SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(GSM_SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Dedicated client for full GSMArena device specification pages. */
    private val gsmDetailClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .connectTimeout(GSM_DETAIL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(GSM_DETAIL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(GSM_DETAIL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Caches up to 200 live GSMArena autocomplete queries for instant repeat lookups. */
    private val liveSearchCache = object : LruCache<String, List<AutocompletePhoneItem>>(200) {}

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
     * Builds progressively trimmed + brand-normalized queries so queries like `"Samsung M01"`
     * immediately match GSMArena's `"Samsung Galaxy M01"` and in-progress queries return real devices.
     */
    private fun buildProgressiveQueries(cleanedQuery: String): List<String> {
        val tokens = cleanedQuery.trim().split(MULTI_WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()

        val out = LinkedHashSet<String>()
        val joined = tokens.joinToString(" ")
        val lowerJoined = joined.lowercase(Locale.ROOT)

        // GSMArena indexes Samsung phones as "Samsung Galaxy <Model>" — expand "Samsung M01" -> "Samsung Galaxy M01"
        if (lowerJoined.startsWith("samsung ") && !lowerJoined.startsWith("samsung galaxy ") && tokens.size >= 2) {
            out.add("Samsung Galaxy ${tokens.drop(1).joinToString(" ")}")
        }
        out.add(joined)

        if (lowerJoined.startsWith("moto ") && tokens.size >= 2) {
            out.add("Motorola ${tokens.drop(1).joinToString(" ")}")
        }

        // Brand-stripped fallback (e.g. "Vivo T4 Ultra" -> "T4 Ultra") before trimming modifiers
        val noBrand = SmartQueryEngine.dropLeadingBrand(joined).trim()
        if (!noBrand.equals(joined, ignoreCase = true) && noBrand.length >= 3 && noBrand.any(Char::isDigit)) {
            out.add(noBrand)
        }

        // Progressive trailing word trimming (e.g., "vivo X200 Pro Ultra" -> "vivo X200 Pro" -> "vivo X200")
        for (len in (tokens.size - 1) downTo 1) {
            val candidate = tokens.take(len).joinToString(" ").trim()
            if (candidate.length >= 2) {
                out.add(candidate)
            }
            if (out.size >= 6) break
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

        return out.take(6).toList()
    }

    /**
     * Queries BOTH GSMArena search endpoints (`results.php3?sQuickSearch=yes&sName=` and
     * `res.php3?sSearch=`) with brand-stripped fallback and merges ranked device hits.
     */
    suspend fun searchDevices(query: String, limit: Int = 12): List<AutocompletePhoneItem> =
        withContext(Dispatchers.IO) {
            val cleaned = SmartQueryEngine.normalizeQueryForAi(query).coreQuery.ifBlank { query.trim() }
            if (cleaned.length < 2) return@withContext emptyList()

            val fullCacheKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
            val progressiveQueries = buildProgressiveQueries(cleaned)

            val resolved = withTimeoutOrNull(9_000L) {
                for (candidate in progressiveQueries.take(4)) {
                    currentCoroutineContext().ensureActive()
                    val hits = fetchMergedLiveGsmEndpoints(candidate, limit)
                    if (hits.isNotEmpty()) {
                        val candKey = SmartQueryEngine.normalizeModelKeyForMatch(candidate)
                        if (candKey.length >= 2) {
                            liveSearchCache.put(candKey, hits)
                        }
                        if (fullCacheKey.length >= 2) {
                            liveSearchCache.put(fullCacheKey, hits)
                        }
                        return@withTimeoutOrNull hits
                    }
                }
                emptyList()
            }.orEmpty()

            rankAutocompleteItems(resolved, cleaned, limit)
        }

    /**
     * 100% Dynamic Fast Parallel Live GSMArena Autocomplete:
     * 1. Checks 200-entry LruCache for instant repeat hits.
     * 2. Races GSMArena's `res.php3?sSearch=` and `results.php3?sQuickSearch=yes&sName=` endpoints
     *    in parallel with full mobile Chrome headers + Referer, handling direct device redirects.
     * 3. Expands brand shorthands (`"Samsung M01"` -> `"Samsung Galaxy M01"`), tries brand-stripped
     *    fallback, and progressively trims trailing words/digits when a full query returns 0 hits.
     */
    suspend fun searchLiveAutocomplete(query: String, limit: Int = 25): List<AutocompletePhoneItem> =
        withContext(Dispatchers.IO) {
            val cleaned = SmartQueryEngine.normalizeQueryForAi(query).coreQuery.ifBlank { query.trim() }
            if (cleaned.length < 2) return@withContext emptyList()

            val fullCacheKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
            liveSearchCache.get(fullCacheKey)?.takeIf { it.isNotEmpty() }?.let { cached ->
                return@withContext rankAutocompleteItems(cached, cleaned, limit)
            }

            val progressiveQueries = buildProgressiveQueries(cleaned)
            val resolved = withTimeoutOrNull(8_500L) {
                for (candidate in progressiveQueries) {
                    currentCoroutineContext().ensureActive()
                    val candKey = SmartQueryEngine.normalizeModelKeyForMatch(candidate)
                    if (candKey.length < 2) continue

                    liveSearchCache.get(candKey)?.takeIf { it.isNotEmpty() }?.let { cachedHits ->
                        if (candKey != fullCacheKey) {
                            liveSearchCache.put(fullCacheKey, cachedHits)
                        }
                        return@withTimeoutOrNull cachedHits
                    }

                    val hits = raceLiveGsmEndpoints(candidate, limit)
                    if (hits.isNotEmpty()) {
                        liveSearchCache.put(candKey, hits)
                        if (candKey != fullCacheKey) {
                            liveSearchCache.put(fullCacheKey, hits)
                        }
                        return@withTimeoutOrNull hits
                    }
                }
                emptyList()
            }.orEmpty()

            rankAutocompleteItems(resolved, cleaned, limit)
        }

    private suspend fun fetchMergedLiveGsmEndpoints(
        candidate: String,
        limit: Int
    ): List<AutocompletePhoneItem> = coroutineScope {
        val encoded = URLEncoder.encode(candidate, "UTF-8")
        val fullSearchUrl = "${GSM_BASE_URL}res.php3?sSearch=$encoded"
        val quickUrl = "${GSM_BASE_URL}results.php3?sQuickSearch=yes&sName=$encoded"

        val fullDeferred = async(Dispatchers.IO) { fetchSearchListFromUrl(fullSearchUrl, limit) }
        val quickDeferred = async(Dispatchers.IO) { fetchSearchListFromUrl(quickUrl, limit) }

        val merged = LinkedHashMap<String, AutocompletePhoneItem>(limit * 2)
        val results = withTimeoutOrNull(GSM_SEARCH_TIMEOUT_MS + 600L) {
            listOf(fullDeferred.await(), quickDeferred.await())
        }.orEmpty()

        for (batch in results) {
            for (item in batch) {
                val existing = merged[item.modelKey]
                if (existing == null) {
                    merged[item.modelKey] = item
                } else {
                    merged[item.modelKey] = existing.copy(
                        imageUrl = existing.imageUrl.ifBlank { item.imageUrl },
                        gsmArenaUrl = existing.gsmArenaUrl.ifBlank { item.gsmArenaUrl },
                        displayInches = if (existing.displayInches > 4.0) existing.displayInches else item.displayInches,
                        heightMm = if (existing.heightMm > 0.0) existing.heightMm else item.heightMm,
                        widthMm = if (existing.widthMm > 0.0) existing.widthMm else item.widthMm,
                        specSnippet = existing.specSnippet.ifBlank { item.specSnippet },
                        cachedSpec = existing.cachedSpec ?: item.cachedSpec
                    )
                }
            }
        }
        merged.values.toList()
    }

    /**
     * Queries GSMArena's `res.php3?sSearch=` and `results.php3?sQuickSearch=yes&sName=` endpoints
     * concurrently via coroutineScope { async }, returning immediately on the first valid response.
     */
    private suspend fun raceLiveGsmEndpoints(
        candidate: String,
        limit: Int
    ): List<AutocompletePhoneItem> = coroutineScope {
        val encoded = URLEncoder.encode(candidate, "UTF-8")
        val fullSearchUrl = "${GSM_BASE_URL}res.php3?sSearch=$encoded"
        val quickUrl = "${GSM_BASE_URL}results.php3?sQuickSearch=yes&sName=$encoded"

        val firstNonEmpty = CompletableDeferred<List<AutocompletePhoneItem>>()
        val remaining = AtomicInteger(2)

        val fullJob = async(Dispatchers.IO) {
            val hits = fetchSearchListFromUrl(fullSearchUrl, limit)
            if (hits.isNotEmpty()) {
                firstNonEmpty.complete(hits)
            } else if (remaining.decrementAndGet() == 0) {
                firstNonEmpty.complete(emptyList())
            }
            hits
        }

        val quickJob = async(Dispatchers.IO) {
            val hits = fetchSearchListFromUrl(quickUrl, limit)
            if (hits.isNotEmpty()) {
                firstNonEmpty.complete(hits)
            } else if (remaining.decrementAndGet() == 0) {
                firstNonEmpty.complete(emptyList())
            }
            hits
        }

        val winner = withTimeoutOrNull(GSM_SEARCH_TIMEOUT_MS + 400L) {
            firstNonEmpty.await()
        }.orEmpty()

        fullJob.cancel()
        quickJob.cancel()
        winner
    }

    private fun normalizeGsmUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) ->
                "https://" + trimmed.substring("http://".length)
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> "$GSM_BASE_URL${trimmed.trimStart('/')}"
        }
    }

    /**
     * Parses both GSMArena `res.php3?sSearch=...` (`<strong><span>Model</span></strong>`),
     * `results.php3?sQuickSearch=yes&sName=...` (`<span>Brand<br>Model</span>`), AND direct
     * device-page HTTP redirects (`h1.specs-phone-name-title`) cleanly with HTTPS URL normalization.
     */
    private fun fetchSearchListFromUrl(url: String, limit: Int): List<AutocompletePhoneItem> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", GSM_BASE_URL)
                .header("Upgrade-Insecure-Requests", "1")
                .build()

            gsmSearchClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return emptyList()

                val finalRequestUrl = normalizeGsmUrl(resp.request.url.toString()).ifBlank { GSM_BASE_URL }
                val doc = Jsoup.parse(html, finalRequestUrl)
                val items = ArrayList<AutocompletePhoneItem>(limit)
                val seen = HashSet<String>()

                val anchors = doc.select("div.makers ul li a, div.makers a, .section-body ul li a")
                for (a in anchors) {
                    val href = a.attr("href").trim()
                    if (href.isBlank() || href.startsWith("#") || !href.contains(".php")) continue
                    if (NON_DEVICE_HREF_REGEX.containsMatchIn(href)) continue

                    // Handle both <strong><span>Model</span></strong> and <span>Brand<br>Model</span> cleanly
                    val labelElement = a.selectFirst("strong > span")
                        ?: a.selectFirst("strong span")
                        ?: a.selectFirst("span")
                        ?: a.selectFirst("strong")
                        ?: a
                    val rawLabelHtml = labelElement.html()
                    val normalizedName = Jsoup.parseBodyFragment(rawLabelHtml.replace(BR_TAG_REGEX, " "))
                        .text()
                        .replace(MULTI_WHITESPACE_REGEX, " ")
                        .trim()
                    if (normalizedName.length < 2) continue

                    val key = SmartQueryEngine.normalizeModelKeyForMatch(normalizedName)
                    if (key.length < 2 || !seen.add(key)) continue

                    val fullUrl = normalizeGsmUrl(a.absUrl("href").ifBlank { href })

                    val imgEl = a.selectFirst("img")
                    val imgSrc = normalizeGsmUrl(
                        imgEl?.absUrl("src")?.trim()?.takeIf { it.isNotBlank() }
                            ?: imgEl?.attr("src")?.trim()?.takeIf { it.isNotBlank() }
                            ?: imgEl?.absUrl("data-src")?.trim()?.takeIf { it.isNotBlank() }
                            ?: imgEl?.attr("data-src")?.trim()
                    )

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

                // Handle direct GSMArena 302 redirect straight to the device spec page
                if (items.isEmpty()) {
                    parseDeviceSpecDocument(doc, finalRequestUrl, null)?.let { directSpec ->
                        items.add(
                            AutocompletePhoneItem(
                                modelKey = directSpec.modelKey,
                                model = directSpec.model,
                                brand = directSpec.brand,
                                imageUrl = directSpec.imageUrl,
                                gsmArenaUrl = directSpec.gsmArenaUrl,
                                deviceType = directSpec.formattedDeviceTypeLabel(),
                                displayInches = directSpec.displayInches,
                                heightMm = directSpec.heightMm,
                                widthMm = directSpec.widthMm,
                                specSnippet = directSpec.formattedDimensionsBadge(),
                                isCached = false,
                                cachedSpec = directSpec
                            )
                        )
                    }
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
     * Resolves a phone or tablet's full specification live from GSMArena (cached in Room after first lookup):
     * 1) Checks Room cache for previously searched/selected devices (instant 0ms repeat hit).
     * 2) Otherwise scrapes live GSMArena device page using exact dropdown URL or top live search match.
     * 3) Saves fetched spec to Room DeviceSpecDao and prefetches product photo into Coil disk cache.
     */
    suspend fun getDeviceSpec(
        query: String,
        preferredDetailUrl: String? = null,
        forceRefresh: Boolean = false
    ): DeviceSpecEntity? = getOrFetchDeviceSpec(query, preferredDetailUrl, forceRefresh)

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

        val cached = findBestLocalSpec(cleanModel, targetKey)
        if (cached != null && !forceRefresh && cached.hasValidDimensions() && cached.imageUrl.isNotBlank()) {
            prefetchImage(cached.imageUrl)
            return@withContext cached
        }

        val liveSpec = withTimeoutOrNull(11_000L) {
            val explicitUrl = preferredDetailUrl?.takeIf { it.isNotBlank() }?.let(::normalizeGsmUrl)
                ?: cached?.gsmArenaUrl?.takeIf { it.isNotBlank() }?.let(::normalizeGsmUrl)
            if (explicitUrl != null) {
                scrapeDeviceSpecPage(explicitUrl, cached)
            } else {
                val bestItem = resolveBestGsmArenaItem(cleanModel)
                val directSpec = bestItem?.cachedSpec
                if (directSpec != null && directSpec.hasValidDimensions() && directSpec.imageUrl.isNotBlank()) {
                    directSpec
                } else {
                    val url = bestItem?.gsmArenaUrl?.takeIf { it.isNotBlank() }?.let(::normalizeGsmUrl)
                    if (url.isNullOrBlank()) null else scrapeDeviceSpecPage(url, cached)
                }
            }
        }

        if (liveSpec != null) {
            val merged = if (cached != null && cached.modelKey == liveSpec.modelKey) {
                liveSpec.copy(
                    fitYesCount = cached.fitYesCount,
                    fitNoCount = cached.fitNoCount,
                    excludedModelsJson = cached.excludedModelsJson
                )
            } else {
                liveSpec
            }
            dao.upsert(merged)
            if (merged.imageUrl.isNotBlank()) prefetchImage(merged.imageUrl)
            return@withContext merged
        }

        cached?.also {
            if (it.imageUrl.isNotBlank()) prefetchImage(it.imageUrl)
        }
    }

    suspend fun findBestLocalSpec(query: String, precomputedKey: String? = null): DeviceSpecEntity? =
        withContext(Dispatchers.IO) {
            purgeLegacyOfflineSeedsOnce()
            val key = precomputedKey ?: SmartQueryEngine.normalizeModelKeyForMatch(query)
            if (key.length < 2) return@withContext null
            dao.getByKey(key)?.let { return@withContext it }

            // Check strict brand-equivalent keys ("Samsung M01" <-> "Samsung Galaxy M01") with zero suffix leakage
            for (equivKey in SmartQueryEngine.equivalentModelKeys(query)) {
                if (equivKey != key && equivKey.length >= 2) {
                    dao.getByKey(equivKey)?.let { return@withContext it }
                }
            }

            val candidates = dao.searchDevices(query = query.trim(), compactKey = key, limit = 12)
            if (candidates.isEmpty()) return@withContext null

            candidates.firstOrNull { cand ->
                SmartQueryEngine.areExactSameModel(query, cand.model) ||
                    cand.knownAsList().any { SmartQueryEngine.areExactSameModel(query, it) }
            }?.let { return@withContext it }

            val nonConflicting = candidates.filterNot { SmartQueryEngine.hasSeriesVariantConflict(query, it.model) }
            val best = nonConflicting.maxByOrNull { SmartQueryEngine.fuzzyScore(query, it.model) }
                ?: return@withContext null
            val score = SmartQueryEngine.fuzzyScore(query, best.model)
            val conflict = SmartQueryEngine.hasTierOrScreenConflict(query, best.model)
            if (score >= 0.88 && !conflict) best else null
        }

    private suspend fun resolveBestGsmArenaItem(query: String): AutocompletePhoneItem? {
        val hits = searchDevices(query, limit = 12)
        if (hits.isEmpty()) return null
        // Strict whole-model match first ("Samsung M01" -> "Samsung Galaxy M01", NEVER "M01s")
        hits.firstOrNull { SmartQueryEngine.areExactSameModel(query, it.model) }?.let { return it }
        val nonConflicting = hits.filterNot { SmartQueryEngine.hasSeriesVariantConflict(query, it.model) }
        val ranked = nonConflicting
            .filterNot { SmartQueryEngine.hasTierOrScreenConflict(query, it.model) }
            .maxByOrNull { SmartQueryEngine.fuzzyScore(query, it.model) }
            ?: nonConflicting.firstOrNull()
        val score = ranked?.let { SmartQueryEngine.fuzzyScore(query, it.model) } ?: 0.0
        return if (score >= 0.65) ranked else null
    }

    private fun scrapeDeviceSpecPage(detailUrl: String, fallback: DeviceSpecEntity?): DeviceSpecEntity? {
        val safeUrl = normalizeGsmUrl(detailUrl).ifBlank { return null }
        return try {
            val req = Request.Builder()
                .url(safeUrl)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", GSM_BASE_URL)
                .header("Upgrade-Insecure-Requests", "1")
                .build()

            gsmDetailClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null

                val resolvedUrl = normalizeGsmUrl(resp.request.url.toString()).ifBlank { safeUrl }
                val doc = Jsoup.parse(html, resolvedUrl)
                parseDeviceSpecDocument(doc, resolvedUrl, fallback)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "GSMArena detail scrape skipped ($safeUrl): ${t.message}")
            null
        }
    }

    private fun parseDeviceSpecDocument(
        doc: org.jsoup.nodes.Document,
        detailUrl: String,
        fallback: DeviceSpecEntity?
    ): DeviceSpecEntity? {
        val title = doc.selectFirst("h1.specs-phone-name-title")?.text()?.trim()
            ?.ifBlank { fallback?.model.orEmpty() }
            ?: fallback?.model.orEmpty()
        if (title.isBlank()) return null

        val imgEl = doc.selectFirst(".specs-photo-main img")
        val ogImage = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim().orEmpty()
        val rawImg = imgEl?.absUrl("src")?.trim()?.takeIf { it.isNotBlank() }
            ?: imgEl?.attr("src")?.trim()?.takeIf { it.isNotBlank() }
            ?: imgEl?.absUrl("data-src")?.trim()?.takeIf { it.isNotBlank() }
            ?: imgEl?.attr("data-src")?.trim()?.takeIf { it.isNotBlank() }
            ?: ogImage.takeIf { it.isNotBlank() }
            ?: fallback?.imageUrl.orEmpty()
        val imgSrc = normalizeGsmUrl(rawImg)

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
            gsmArenaUrl = detailUrl,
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

    /**
     * Mandatory GSMArena Physical Guardrail for all Online AI suggestions:
     * - Rejects suffix/variant conflicts (`M01` vs `M01s`, `T5` vs `T5x`).
     * - When GSMArena specs are available for both hero and candidate (checking Room cache first,
     *   then fast live GSMArena lookup), rejects any candidate whose display diagonal differs by
     *   > 0.04", body height or width differs by > 0.25mm, or Flat/Curved profile differs.
     */
    suspend fun verifyOnlineAiCandidateCompatibility(
        hero: DeviceSpecEntity?,
        searchedModel: String,
        candidateModel: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (SmartQueryEngine.areExactSameModel(searchedModel, candidateModel)) return@withContext false
        if (SmartQueryEngine.hasSeriesVariantConflict(searchedModel, candidateModel)) return@withContext false
        if (SmartQueryEngine.hasTierOrScreenConflict(searchedModel, candidateModel) &&
            !SmartQueryEngine.areVerifiedTwins(searchedModel, candidateModel)
        ) {
            return@withContext false
        }
        if (hero == null) return@withContext true

        val candSpec = findBestLocalSpec(candidateModel)
            ?: withTimeoutOrNull(3_000L) { getDeviceSpec(candidateModel) }
            ?: return@withContext true

        if (SmartQueryEngine.areExactSameModel(hero.model, candSpec.model)) return@withContext false
        if (hero.isTablet() != candSpec.isTablet()) return@withContext false
        if (hero.isCurved != candSpec.isCurved) return@withContext false

        val inchTol = if (hero.isTablet()) 0.12 else ONLINE_AI_DISPLAY_TOLERANCE
        if (hero.displayInches > 4.0 && candSpec.displayInches > 4.0) {
            if (abs(hero.displayInches - candSpec.displayInches) > inchTol) {
                return@withContext false
            }
        }
        val dimTol = if (hero.isTablet()) 0.60 else ONLINE_AI_DIM_TOLERANCE_MM
        if (hero.hasValidDimensions() && candSpec.hasValidDimensions()) {
            if (abs(hero.heightMm - candSpec.heightMm) > dimTol ||
                abs(hero.widthMm - candSpec.widthMm) > dimTol
            ) {
                return@withContext false
            }
        }
        true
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
        if (url.isBlank()) return
        try {
            val req = ImageRequest.Builder(appContext)
                .data(url)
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
        dao.clearAll()
        _syncProgress.value = DeviceCacheSyncProgress(
            isRunning = false,
            completed = 0,
            total = 0,
            statusMessage = "Cached GSMArena specs cleared"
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
                lower.startsWith("samsung ") && !lower.startsWith("samsung galaxy ") ->
                    "samsung-galaxy-${lower.removePrefix("samsung ").trim()}"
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
                else -> model.trim().substringBefore(' ').replaceFirstChar { it.uppercase(Locale.ROOT) }.ifBlank { "Other" }
            }
        }
    }
}
