package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val GSM_TAG = "GsmArenaRepository"
private const val GSM_BASE_URL = "https://www.gsmarena.com/"
private const val GSM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val GSM_SEARCH_TIMEOUT_MS = 2_500L
private const val GSM_DETAIL_TIMEOUT_MS = 4_500L
private const val HEIGHT_TOLERANCE_MM = 0.20
private const val WIDTH_TOLERANCE_MM = 0.15
private const val DISPLAY_INCHES_TOLERANCE = 0.03

private val DIMENSIONS_MM_REGEX = Regex("""(\d{3}(?:\.\d{1,2})?)\s*[x×]\s*(\d{2,3}(?:\.\d{1,2})?)""")
private val DISPLAY_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*inches""", RegexOption.IGNORE_CASE)
private val QUICK_INCHES_REGEX = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*(?:["”″]|-?\s*inch(?:es)?)""", RegexOption.IGNORE_CASE)
private val QUICK_YEAR_REGEX = Regex("""\b(202[0-6]|201[89])\b""")
private val SCREEN_AREA_CM2_REGEX = Regex("""(\d{2,3}(?:\.\d{1,2})?)\s*cm2""", RegexOption.IGNORE_CASE)
private val BODY_RATIO_PCT_REGEX = Regex("""~?\s*(\d{2}(?:\.\d{1,2})?)%\s*screen-to-body""", RegexOption.IGNORE_CASE)
private val CURVED_SPEC_REGEX = Regex("""(?i)\b(curved|3d\s+curved|quad[- ]?curved|waterfall|dual[- ]?edge|edge\s+display)\b""")
private val PILL_SPEC_REGEX = Regex("""(?i)\b(dynamic\s+island|pill[- ]?shaped|capsule\s+cutout|magic\s+capsule)\b""")
private val WATERDROP_SPEC_REGEX = Regex("""(?i)\b(waterdrop|dewdrop|teardrop|v[- ]?notch|u[- ]?notch|infinity[- ]?v|infinity[- ]?u|mini[- ]?drop)\b""")
private val NOTCH_SPEC_REGEX = Regex("""(?i)\b(wide\s+notch|face\s+id\s+notch)\b""")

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
    val isOffline: Boolean = true,
    val cachedSpec: DeviceSpecEntity? = null
) {
    fun isTablet(): Boolean =
        deviceType.equals(DeviceSpecEntity.DEVICE_TYPE_TABLET, ignoreCase = true) ||
            displayInches >= 7.8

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
data class OfflineSpecSyncProgress(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val currentModel: String = "",
    val statusMessage: String = "Ready for offline spec pack sync"
)

class GsmArenaRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dao: DeviceSpecDao by lazy { AppDatabase.getDatabase(appContext).deviceSpecDao() }
    private val seedMutex = Mutex()
    @Volatile
    private var seededOnce = false

    /** Fast 2.5s client for live GSMArena quicksearch autocomplete. */
    private val gsmSearchClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .connectTimeout(GSM_SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(GSM_SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(GSM_SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Dedicated client for full GSMArena device spec pages. */
    private val gsmDetailClient: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .connectTimeout(GSM_DETAIL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(GSM_DETAIL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(GSM_DETAIL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Caches up to 150 fetched GSMArena autocomplete search queries for instant repeat lookups. */
    private val liveSearchCache = object : LruCache<String, List<AutocompletePhoneItem>>(150) {}

    private val _syncProgress = MutableStateFlow(OfflineSpecSyncProgress())
    val syncProgress: StateFlow<OfflineSpecSyncProgress> = _syncProgress.asStateFlow()
    private var syncJob: Job? = null

    fun observeCachedDeviceCount(): Flow<Int> = dao.observeCount()

    fun observeDeviceByKey(modelKey: String): Flow<DeviceSpecEntity?> = dao.observeByKey(modelKey)

    /**
     * Lazily seeds the bundled 640+ Phone & Tablet asset into Room off the main thread.
     * Uses IGNORE conflict strategy so user votes, exclusions, and fresher scraped rows stay intact.
     */
    suspend fun ensureOfflineDbSeeded(): Int = withContext(Dispatchers.IO) {
        if (seededOnce) return@withContext dao.getCount()
        seedMutex.withLock {
            if (seededOnce) return@withContext dao.getCount()
            try {
                val jsonText = appContext.assets.open("gsmarena_offline_db.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val arr = JSONArray(jsonText)
                val entities = ArrayList<DeviceSpecEntity>(arr.length())
                val now = System.currentTimeMillis()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val model = obj.optString("model", "").trim()
                    if (model.isEmpty()) continue
                    val modelKey = SmartQueryEngine.normalizeModelKeyForMatch(model)
                    if (modelKey.isEmpty()) continue
                    val displayInches = obj.optDouble("displayInches", 0.0)
                    val explicitType = obj.optString("deviceType", "").trim().ifBlank { null }
                    val resolvedDeviceType = DeviceSpecEntity.inferDeviceType(model, displayInches, explicitType)
                    val knownArr = obj.optJSONArray("knownAs")
                    val knownList = ArrayList<String>()
                    if (knownArr != null) {
                        for (j in 0 until knownArr.length()) {
                            val alias = knownArr.optString(j, "").trim()
                            if (alias.isNotEmpty()) knownList.add(alias)
                        }
                    }
                    entities.add(
                        DeviceSpecEntity(
                            modelKey = modelKey,
                            model = model,
                            brand = obj.optString("brand", extractBrandFromModel(model)).trim(),
                            deviceType = resolvedDeviceType,
                            heightMm = obj.optDouble("heightMm", 0.0),
                            widthMm = obj.optDouble("widthMm", 0.0),
                            screenAreaCm2 = obj.optDouble("screenAreaCm2", 0.0),
                            bodyToScreenPct = obj.optDouble("bodyToScreenPct", 0.0),
                            displayInches = displayInches,
                            isCurved = obj.optBoolean("isCurved", false),
                            cutoutType = obj.optString(
                                "cutoutType",
                                if (resolvedDeviceType == DeviceSpecEntity.DEVICE_TYPE_TABLET) "bezel" else "punch"
                            ).trim().lowercase(Locale.ROOT),
                            knownAsJson = DeviceSpecEntity.encodeStringListJson(knownList),
                            imageUrl = obj.optString("imageUrl", "").trim(),
                            gsmArenaUrl = obj.optString("gsmArenaUrl", "").trim(),
                            lastUpdated = now,
                            isOfflineSeed = true
                        )
                    )
                }
                if (entities.isNotEmpty()) {
                    dao.insertAllIgnore(entities)
                }
                seededOnce = true
                dao.getCount()
            } catch (t: Throwable) {
                Log.w(GSM_TAG, "Failed to seed gsmarena_offline_db.json: ${t.message}")
                0
            }
        }
    }

    /**
     * Instant (0ms) Room autocomplete lookup with progressive prefix fallback + 5-tier relevance ranking.
     * Even if a full typed string like "OPPO FIND X10 PRO MAX" has 0 exact hits, progressively trims
     * trailing tokens ("OPPO FIND X10 PRO" -> "OPPO FIND X10" -> "OPPO FIND") so the user always sees
     * a continuous selectable list of matching real devices.
     */
    suspend fun searchLocalAutocomplete(
        query: String,
        limit: Int = 25,
        filter: DeviceTypeFilter = DeviceTypeFilter.ALL
    ): List<AutocompletePhoneItem> = withContext(Dispatchers.IO) {
        val rawTrimmed = query.trim()
        val cleaned = SmartQueryEngine.normalizeQueryForAi(rawTrimmed).coreQuery.ifBlank { rawTrimmed }
        if (cleaned.length < 2) return@withContext emptyList()
        ensureOfflineDbSeeded()

        val mergedRows = LinkedHashMap<String, DeviceSpecEntity>()
        val progressiveQueries = buildProgressiveQueries(cleaned)
        for (candidateQuery in progressiveQueries) {
            val compactKey = SmartQueryEngine.normalizeModelKeyForMatch(candidateQuery)
            if (compactKey.length < 2) continue
            val batch = when (filter) {
                DeviceTypeFilter.ALL -> dao.searchDevices(query = candidateQuery, compactKey = compactKey, limit = 100)
                DeviceTypeFilter.PHONE -> dao.searchDevicesByType(
                    query = candidateQuery,
                    compactKey = compactKey,
                    deviceType = DeviceSpecEntity.DEVICE_TYPE_PHONE,
                    limit = 100
                )
                DeviceTypeFilter.TABLET -> dao.searchDevicesByType(
                    query = candidateQuery,
                    compactKey = compactKey,
                    deviceType = DeviceSpecEntity.DEVICE_TYPE_TABLET,
                    limit = 100
                )
            }
            for (row in batch) {
                mergedRows.putIfAbsent(row.modelKey, row)
            }
            if (mergedRows.size >= 8) break
        }

        val fullCompact = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
        val ranked = rankSpecsForAutocomplete(mergedRows.values.toList(), cleaned, fullCompact)
        ranked.take(limit).map { row ->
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
                isOffline = true,
                cachedSpec = row
            )
        }
    }

    fun rankAutocompleteItems(
        items: List<AutocompletePhoneItem>,
        rawQuery: String,
        limit: Int = 25
    ): List<AutocompletePhoneItem> {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        val qCompact = SmartQueryEngine.normalizeModelKeyForMatch(rawQuery)
        if (q.isEmpty()) return items.take(limit)
        return items
            .distinctBy { it.modelKey }
            .sortedWith(
                compareBy<AutocompletePhoneItem>(
                    { computeAutocompleteTier(it.model, it.cachedSpec?.knownAsList().orEmpty(), q, qCompact) },
                    { !it.isOffline },
                    { it.model.length },
                    { it.model.lowercase(Locale.ROOT) }
                )
            )
            .take(limit)
    }

    private fun rankSpecsForAutocomplete(
        rows: List<DeviceSpecEntity>,
        cleanedQuery: String,
        compactKey: String
    ): List<DeviceSpecEntity> {
        val qLower = cleanedQuery.trim().lowercase(Locale.ROOT)
        return rows.sortedWith(
            compareBy<DeviceSpecEntity>(
                { computeAutocompleteTier(it.model, it.knownAsList(), qLower, compactKey) },
                { it.model.length },
                { it.model.lowercase(Locale.ROOT) }
            )
        )
    }

    private fun computeAutocompleteTier(
        model: String,
        knownAs: List<String>,
        qLower: String,
        qCompact: String
    ): Int {
        val fullLower = model.trim().lowercase(Locale.ROOT)
        val noBrand = SmartQueryEngine.dropLeadingBrand(model).trim().lowercase(Locale.ROOT)
        val noBrandCompact = SmartQueryEngine.normalizeModelKeyForMatch(noBrand)
        val fullCompact = SmartQueryEngine.normalizeModelKeyForMatch(model)

        // Priority 1: Exact model match
        if (fullLower == qLower || noBrand == qLower || fullCompact == qCompact || noBrandCompact == qCompact) {
            return 0
        }
        // Priority 2: Model name without brand starts with query ("vivo T5 Pro" -> "t5 pro" starts with "t5")
        if (noBrand.startsWith(qLower) || (qCompact.length >= 2 && noBrandCompact.startsWith(qCompact))) {
            return 1
        }
        // Priority 3: Full brand + model starts with query
        if (fullLower.startsWith(qLower) || (qCompact.length >= 2 && fullCompact.startsWith(qCompact))) {
            return 2
        }
        // Priority 4: Whole-word token match in model or knownAs aliases
        val words = fullLower.split(Regex("""[\s\-/+]+""")).filter { it.isNotEmpty() }
        val qTokens = qLower.split(Regex("""[\s\-/+]+""")).filter { it.length >= 2 }
        if (words.any { it == qLower || it.startsWith(qLower) }) {
            return 3
        }
        if (qTokens.size >= 2 && qTokens.count { qt -> words.any { w -> w == qt || w.startsWith(qt) } } >= 2) {
            return 3
        }
        if (knownAs.any { alias ->
                val aLower = alias.lowercase(Locale.ROOT)
                val aNoBrand = SmartQueryEngine.dropLeadingBrand(alias).lowercase(Locale.ROOT)
                aLower == qLower || aNoBrand.startsWith(qLower) || aLower.split(Regex("""[\s\-/+]+""")).any { it == qLower || it.startsWith(qLower) }
            }
        ) {
            return 4
        }
        // Priority 5: Substring / prefix-trimmed fallback match
        return 5
    }

    /**
     * Builds progressively shorter prefix queries for continuous auto-select fallback:
     * e.g., "OPPO FIND X10 PRO MAX" -> ["OPPO FIND X10 PRO MAX", "OPPO FIND X10 PRO", "OPPO FIND X10", "OPPO FIND"]
     */
    private fun buildProgressiveQueries(cleanedQuery: String): List<String> {
        val tokens = cleanedQuery.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out.add(tokens.joinToString(" "))
        for (len in (tokens.size - 1) downTo 1) {
            val candidate = tokens.take(len).joinToString(" ").trim()
            if (candidate.length >= 2) {
                out.add(candidate)
            }
            if (out.size >= 4) break
        }
        return out.toList()
    }

    /**
     * Reliable GSMArena live autocomplete with:
     * - 150-entry LruCache for instant repeat hits
     * - 2500ms per-request timeout + proper mobile Chrome headers & Referer
     * - Primary sQuickSearch endpoint with res.php3 fallback
     * - Progressive trailing-word trim fallback so unrecognized long strings ("OPPO FIND X10 PRO MAX")
     *   continuously yield real GSMArena models instead of hanging empty.
     */
    suspend fun searchLiveAutocomplete(query: String, limit: Int = 20): List<AutocompletePhoneItem> =
        withContext(Dispatchers.IO) {
            val cleaned = SmartQueryEngine.normalizeQueryForAi(query).coreQuery.ifBlank { query.trim() }
            if (cleaned.length < 2) return@withContext emptyList()

            val fullCacheKey = SmartQueryEngine.normalizeModelKeyForMatch(cleaned)
            liveSearchCache.get(fullCacheKey)?.let { cached ->
                return@withContext cached.take(limit)
            }

            val progressiveQueries = buildProgressiveQueries(cleaned)
            val resolved = withTimeoutOrNull(4_800L) {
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

                    val encoded = URLEncoder.encode(candidate, "UTF-8")
                    val primaryUrl = "${GSM_BASE_URL}results.php3?sQuickSearch=yes&sName=$encoded"
                    val primaryHits = fetchSearchListFromUrl(primaryUrl, limit)
                    if (primaryHits.isNotEmpty()) {
                        liveSearchCache.put(candKey, primaryHits)
                        if (candKey != fullCacheKey) {
                            liveSearchCache.put(fullCacheKey, primaryHits)
                        }
                        return@withTimeoutOrNull primaryHits
                    }

                    currentCoroutineContext().ensureActive()
                    val fallbackUrl = "${GSM_BASE_URL}res.php3?sSearch=$encoded"
                    val fallbackHits = fetchSearchListFromUrl(fallbackUrl, limit)
                    if (fallbackHits.isNotEmpty()) {
                        liveSearchCache.put(candKey, fallbackHits)
                        if (candKey != fullCacheKey) {
                            liveSearchCache.put(fullCacheKey, fallbackHits)
                        }
                        return@withTimeoutOrNull fallbackHits
                    }
                }
                emptyList()
            }.orEmpty()

            resolved.take(limit)
        }

    private fun fetchSearchListFromUrl(url: String, limit: Int): List<AutocompletePhoneItem> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Referer", GSM_BASE_URL)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            gsmSearchClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return emptyList()
                val doc = Jsoup.parse(html)
                val items = ArrayList<AutocompletePhoneItem>(limit)
                val seen = HashSet<String>()

                for (a in doc.select("div.makers ul li a, div.makers a")) {
                    val rawName = a.selectFirst("strong span")?.text()?.trim()
                        ?.ifBlank { a.selectFirst("strong")?.text()?.trim().orEmpty() }
                        ?.ifBlank { a.selectFirst("span")?.text()?.trim().orEmpty() }
                        ?.ifBlank { a.text().trim() }
                        ?: a.text().trim()
                    if (rawName.length < 2) continue
                    val normalizedName = rawName.replace("\n", " ").replace(Regex("\\s+"), " ").trim()
                    val key = SmartQueryEngine.normalizeModelKeyForMatch(normalizedName)
                    if (key.length < 2 || !seen.add(key)) continue

                    val href = a.attr("href").trim()
                    if (href.isBlank() || href.startsWith("#")) continue
                    val fullUrl = if (href.startsWith("http")) href else "$GSM_BASE_URL${href.trimStart('/')}"

                    val imgEl = a.selectFirst("img")
                    val rawImgSrc = imgEl?.attr("src")?.trim().orEmpty()
                    val imgSrc = when {
                        rawImgSrc.startsWith("http") -> rawImgSrc
                        rawImgSrc.startsWith("//") -> "https:$rawImgSrc"
                        rawImgSrc.isNotBlank() -> "$GSM_BASE_URL${rawImgSrc.trimStart('/')}"
                        else -> ""
                    }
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
                    val resolvedType = DeviceSpecEntity.inferDeviceType(normalizedName, parsedInches)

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
                            isOffline = false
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
     * Resolves a phone or tablet's full specification:
     * 1) Checks Room cache (offline DB + previously scraped devices).
     * 2) If missing or missing dimensions/photo (or forceRefresh), scrapes live GSMArena device page,
     *    saves permanently to Room, and prefetches the product photo into Coil's disk cache.
     */
    suspend fun getOrFetchDeviceSpec(
        query: String,
        preferredDetailUrl: String? = null,
        forceRefresh: Boolean = false
    ): DeviceSpecEntity? = withContext(Dispatchers.IO) {
        ensureOfflineDbSeeded()
        val norm = SmartQueryEngine.normalizeQueryForAi(query)
        val cleanModel = norm.coreQuery.ifBlank { query.trim() }
        val targetKey = SmartQueryEngine.normalizeModelKeyForMatch(cleanModel)
        if (targetKey.length < 2) return@withContext null

        val cached = findBestLocalSpec(cleanModel, targetKey)
        if (cached != null && !forceRefresh && cached.hasValidDimensions() && cached.imageUrl.isNotBlank()) {
            prefetchImage(cached.imageUrl)
            return@withContext cached
        }

        val liveSpec = withTimeoutOrNull(GSM_DETAIL_TIMEOUT_MS + 1_500L) {
            val detailUrl = preferredDetailUrl?.takeIf { it.isNotBlank() }
                ?: cached?.gsmArenaUrl?.takeIf { it.isNotBlank() }
                ?: resolveBestGsmArenaUrl(cleanModel)
            if (detailUrl.isNullOrBlank()) null else scrapeDeviceSpecPage(detailUrl, cached)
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
            ensureOfflineDbSeeded()
            val key = precomputedKey ?: SmartQueryEngine.normalizeModelKeyForMatch(query)
            if (key.length < 2) return@withContext null
            dao.getByKey(key)?.let { return@withContext it }

            val candidates = dao.searchDevices(query = query.trim(), compactKey = key, limit = 10)
            if (candidates.isEmpty()) return@withContext null

            // Check exact alias match inside knownAsJson first
            candidates.firstOrNull { cand ->
                cand.knownAsList().any { SmartQueryEngine.normalizeModelKeyForMatch(it) == key }
            }?.let { return@withContext it }

            // Accept high-confidence fuzzy match without tier conflicts
            val best = candidates.maxByOrNull { SmartQueryEngine.fuzzyScore(query, it.model) } ?: return@withContext null
            val score = SmartQueryEngine.fuzzyScore(query, best.model)
            val conflict = SmartQueryEngine.hasTierOrScreenConflict(query, best.model)
            if (score >= 0.86 && !conflict) best else null
        }

    private suspend fun resolveBestGsmArenaUrl(query: String): String? {
        val hits = searchLiveAutocomplete(query, limit = 8)
        if (hits.isEmpty()) return null
        val targetKey = SmartQueryEngine.normalizeModelKeyForMatch(query)
        hits.firstOrNull { it.modelKey == targetKey }?.let { return it.gsmArenaUrl }
        val ranked = hits
            .filterNot { SmartQueryEngine.hasTierOrScreenConflict(query, it.model) }
            .maxByOrNull { SmartQueryEngine.fuzzyScore(query, it.model) }
            ?: hits.firstOrNull()
        val score = ranked?.let { SmartQueryEngine.fuzzyScore(query, it.model) } ?: 0.0
        return if (score >= 0.55) ranked?.gsmArenaUrl else null
    }

    private fun scrapeDeviceSpecPage(detailUrl: String, fallback: DeviceSpecEntity?): DeviceSpecEntity? {
        return try {
            val req = Request.Builder()
                .url(detailUrl)
                .header("User-Agent", GSM_USER_AGENT)
                .header("Referer", GSM_BASE_URL)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            gsmDetailClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null
                val doc = Jsoup.parse(html)

                val title = doc.selectFirst("h1.specs-phone-name-title")?.text()?.trim()
                    ?.ifBlank { fallback?.model.orEmpty() }
                    ?: fallback?.model.orEmpty()
                if (title.isBlank()) return null

                val imgSrc = doc.selectFirst(".specs-photo-main img")?.attr("src")?.trim()
                    ?.ifBlank { fallback?.imageUrl.orEmpty() }
                    ?: fallback?.imageUrl.orEmpty()

                val dimensionsText = doc.selectFirst("[data-spec=dimensions]")?.text().orEmpty()
                val displaySizeText = doc.selectFirst("[data-spec=displaysize]")?.text().orEmpty()
                val displayTypeText = doc.selectFirst("[data-spec=displaytype]")?.text().orEmpty()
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

                // Extract official "Versions" / "Also known as" rebrands
                val knownAs = LinkedHashSet<String>()
                fallback?.knownAsList()?.forEach { knownAs.add(it) }
                val versionsParagraph = doc.selectFirst("p[data-spec=comment]")?.text().orEmpty() + " " +
                    doc.select("tr").filter {
                        val ttl = it.selectFirst("td.ttl")?.text()?.lowercase(Locale.ROOT).orEmpty()
                        ttl.contains("known as") || ttl.contains("versions")
                    }.joinToString(" ") { it.selectFirst("td.nfo")?.text().orEmpty() }

                parseKnownAsAliases(versionsParagraph, title).forEach { knownAs.add(it) }

                val key = SmartQueryEngine.normalizeModelKeyForMatch(title)
                DeviceSpecEntity(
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
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.d(GSM_TAG, "GSMArena detail scrape skipped ($detailUrl): ${t.message}")
            null
        }
    }

    private fun parseKnownAsAliases(text: String, primaryModel: String): List<String> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<String>()
        val knownRegex = Regex("""(?i)(?:also\s+known\s+as|known\s+as|rebranded\s+as)\s+([^.;()]+)""")
        for (match in knownRegex.findAll(text)) {
            val segment = match.groupValues[1]
            segment.split(Regex("""\s*(?:,|/|;|\band\b|\bor\b)\s*""", RegexOption.IGNORE_CASE))
                .map { it.trim().replace(Regex("""(?i)\s+in\s+[a-z\s]+$"""), "").trim() }
                .filter { it.length in 4..36 && !it.equals(primaryModel, ignoreCase = true) && it.any(Char::isDigit) }
                .forEach { out.add(it) }
        }
        return out
    }

    /**
     * Strict Physical Dimension & Screen Profile Lock:
     * Requires same deviceType (Phone vs Tablet), exact same isCurved (Flat vs Curved),
     * exact same cutoutType, display size within ±0.03", and body dimensions within
     * ±0.20mm H × ±0.15mm W (tablets allow ±0.50mm tolerance for bezel cases).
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

        // Factory-confirmed twins with identical display size, flat/curved & cutout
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
     * Source 2 Physical Spec Matcher:
     * Combines official "Known as" rebrands + strict Room dimension matches within ±0.20mm height,
     * ±0.15mm width, and ±0.03" display size (or tablet tolerances) sharing identical deviceType,
     * curved/flat screen shape, and cutout type.
     */
    suspend fun findCompatibleSpecs(spec: DeviceSpecEntity): List<DeviceSpecEntity> = withContext(Dispatchers.IO) {
        ensureOfflineDbSeeded()
        val results = LinkedHashMap<String, DeviceSpecEntity>()

        // 1. Official "Known as" rebrands from the spec itself (verified deviceType, flat/curved & display size)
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

        // 2. Strict physical dimension matches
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
        val local = findBestLocalSpec(modelName)
        local?.imageUrl.orEmpty()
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
                                gsmArenaUrl = best.gsmArenaUrl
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
     * Polite 350ms-throttled offline spec pack sync for Settings -> Performance & Data.
     * Ensures all 640+ phones & tablets are seeded in Room and prefetches their product photos into Coil's disk cache.
     */
    suspend fun downloadOfflineSpecPack() = coroutineScope {
        if (_syncProgress.value.isRunning) return@coroutineScope
        syncJob?.cancel()
        syncJob = launch(Dispatchers.IO) {
            try {
                _syncProgress.value = OfflineSpecSyncProgress(
                    isRunning = true,
                    completed = 0,
                    total = 0,
                    statusMessage = "Seeding offline phone & tablet database..."
                )
                ensureOfflineDbSeeded()
                val allSpecs = dao.getAll()
                val total = allSpecs.size
                if (total == 0) {
                    _syncProgress.value = OfflineSpecSyncProgress(
                        isRunning = false,
                        statusMessage = "Offline spec pack unavailable"
                    )
                    return@launch
                }

                var done = 0
                for (spec in allSpecs) {
                    currentCoroutineContext().ensureActive()
                    _syncProgress.value = OfflineSpecSyncProgress(
                        isRunning = true,
                        completed = done,
                        total = total,
                        currentModel = spec.model,
                        statusMessage = "Caching ${spec.model} (${done + 1}/$total)..."
                    )
                    if (spec.imageUrl.isNotBlank()) {
                        prefetchImage(spec.imageUrl)
                    } else if (spec.gsmArenaUrl.isNotBlank()) {
                        scrapeDeviceSpecPage(spec.gsmArenaUrl, spec)?.let { refreshed ->
                            dao.upsert(refreshed)
                            if (refreshed.imageUrl.isNotBlank()) prefetchImage(refreshed.imageUrl)
                        }
                    }
                    done++
                    if (done % 6 == 0) {
                        delay(350L)
                    }
                }
                _syncProgress.value = OfflineSpecSyncProgress(
                    isRunning = false,
                    completed = total,
                    total = total,
                    statusMessage = "Offline pack ready • $total phones & tablets cached"
                )
            } catch (ce: CancellationException) {
                _syncProgress.value = _syncProgress.value.copy(
                    isRunning = false,
                    statusMessage = "Offline pack sync paused"
                )
                throw ce
            } catch (t: Throwable) {
                _syncProgress.value = _syncProgress.value.copy(
                    isRunning = false,
                    statusMessage = "Sync interrupted: ${t.message ?: "network error"}"
                )
            }
        }
    }

    fun cancelOfflineSpecSync() {
        syncJob?.cancel()
        syncJob = null
        _syncProgress.value = _syncProgress.value.copy(
            isRunning = false,
            statusMessage = "Offline pack sync stopped"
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
                lower.startsWith("lava") -> "Lava"
                lower.startsWith("nokia") || lower.startsWith("hmd") -> "Nokia"
                else -> model.trim().substringBefore(' ').replaceFirstChar { it.uppercase(Locale.ROOT) }.ifBlank { "Other" }
            }
        }
    }
}
