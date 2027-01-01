package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val GSM_CARD_TAG = "GsmArenaModelCardRepo"
private const val GSM_BASE = "https://www.gsmarena.com/"
private const val GSM_CARD_TIMEOUT_SECONDS = 10L
internal const val GSM_CARD_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@Immutable
data class GsmArenaSpecRow(
    val name: String,
    val value: String
)

@Immutable
data class GsmArenaSpecSection(
    val category: String,
    val rows: List<GsmArenaSpecRow>
)

@Immutable
data class GsmArenaModelCardSpecs(
    val deviceUrl: String,
    val modelName: String,
    val brand: String,
    val deviceType: String = "Smartphone",
    val screenSize: String? = null,
    val dimensions: String? = null,
    val resolution: String? = null,
    val displayType: String? = null,
    val launchDate: String? = null,
    val chipset: String? = null,
    val memory: String? = null,
    val battery: String? = null,
    val fullSpecs: List<GsmArenaSpecSection> = emptyList()
) {
    fun hasSummarySpecs(): Boolean = listOf(
        screenSize,
        resolution,
        dimensions,
        chipset,
        memory,
        battery,
        launchDate
    ).any { !it.isNullOrBlank() }

    fun hasAnySpecs(): Boolean = hasSummarySpecs() ||
        !displayType.isNullOrBlank() ||
        fullSpecs.any { it.rows.isNotEmpty() }
}

@Immutable
data class GsmArenaModelCardState(
    val query: String = "",
    val displayModelName: String = "",
    val displayBrand: String = "",
    val deviceTypeLabel: String = "Smartphone",
    val isLoading: Boolean = false,
    val photoUri: String? = null,
    val specs: GsmArenaModelCardSpecs? = null,
    val gsmArenaSearchUrl: String = "",
    val showViewOnGsmArenaButton: Boolean = false
)

internal data class GsmArenaPageFetchSnapshot(
    val requestUrl: String,
    val finalUrl: String,
    val httpStatus: Int,
    val pageTitle: String,
    val isBlockedOrVerification: Boolean,
    val bodyLength: Int,
    val html: String,
    val error: String? = null
)

internal data class GsmArenaLiveLookupReport(
    val query: String,
    val searchSnapshot: GsmArenaPageFetchSnapshot,
    val wasDirectRedirect: Boolean,
    val makerResults: List<Pair<String, String>>,
    val matchedLink: Pair<String, String>?,
    val deviceSnapshot: GsmArenaPageFetchSnapshot?,
    val parsedPage: GsmArenaModelCardRepository.ParsedGsmArenaPage?
)

/**
 * Direct GSMArena photo & specs fetcher written in Kotlin with OkHttp + Jsoup (no PHP server,
 * no API key, no AI):
 * 1. Search: `https://www.gsmarena.com/res.php3?sSearch={url-encoded model}`.
 *    If it redirects straight to a phone page, uses that page.
 * 2. Otherwise reads results from `div.makers ul li a` and opens ONLY the result whose name
 *    exactly matches the searched model (ignoring case, spaces, brand prefix, and 4G/5G;
 *    never takes the first result; keeps T5 vs T5x separate).
 * 3. Title: `h1`.
 * 4. Photo: `div.specs-photo-main img` (rendered via Coil with User-Agent & Referer).
 * 5. Specs: every `table` in `div#specs-list` (`th` category, `td.ttl` name, `td.nfo` value).
 *
 * Caches successful results on device (LruCache + Room). Never caches failures or blocks.
 * Logs HTTP status and page title, and never attempts to bypass verification/block pages.
 */
class GsmArenaModelCardRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dao: GsmArenaModelCardDao by lazy {
        AppDatabase.getDatabase(appContext).gsmArenaModelCardDao()
    }
    private val imagesDir: File by lazy {
        File(appContext.filesDir, "gsmarena_card_images")
    }
    private val memoryCookieJar: CookieJar by lazy {
        object : CookieJar {
            private val store = ConcurrentHashMap<String, List<Cookie>>()

            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val now = System.currentTimeMillis()
                val existing = store[url.host].orEmpty()
                    .filter { it.expiresAt > now && cookies.none { fresh -> fresh.name == it.name } }
                val active = cookies.filter { it.expiresAt > now }
                store[url.host] = existing + active
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val now = System.currentTimeMillis()
                return store[url.host].orEmpty().filter { it.expiresAt > now }
            }
        }
    }
    private val client: OkHttpClient by lazy {
        NetworkHelper.sharedClient(appContext).newBuilder()
            .cookieJar(memoryCookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(GSM_CARD_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(GSM_CARD_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(GSM_CARD_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
    private val memoryCache = object : LruCache<String, GsmArenaModelCardEntity>(150) {}

    /** Ensures strictly one GSMArena HTTP request runs at a time across searches. */
    private val singleRequestMutex = Mutex()

    private sealed class FetchResult<out T> {
        data class Ok<T>(val data: T) : FetchResult<T>()
        data class Failed(val blockedOrRateLimited: Boolean, val reason: String) : FetchResult<Nothing>()
    }

    private sealed class SearchMatchOutcome {
        data class DirectPage(val parsed: ParsedGsmArenaPage) : SearchMatchOutcome()
        data class ResultLink(val deviceUrl: String, val modelName: String) : SearchMatchOutcome()
        data class NotMatchedOrBlocked(val blocked: Boolean, val reason: String) : SearchMatchOutcome()
    }

    internal data class ParsedGsmArenaPage(
        val deviceUrl: String,
        val modelName: String,
        val brand: String,
        val deviceType: String,
        val photoUrl: String?,
        val specs: GsmArenaModelCardSpecs
    )

    /**
     * Background prefetch helper used by [BackgroundSyncWorker] for recently searched models.
     * Skips network I/O when a fresh cached card already exists in Room.
     */
    suspend fun prefetchIfMissingOrStale(
        rawQuery: String,
        maxAgeMs: Long = DEFAULT_PREFETCH_MAX_AGE_MS
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanQuery = rawQuery.trim()
        if (cleanQuery.length < 2) return@withContext false

        val queryKey = normalizeIgnoreCaseAndSpaces(stripNetworkTags(cleanQuery))
        val canonicalKey = normalizeWithoutBrandPrefix(cleanQuery)
        val cached = findCachedExactMatch(cleanQuery, queryKey, canonicalKey)
        val now = System.currentTimeMillis()
        if (cached != null &&
            (cached.hasAnySpecs() || !cached.photoUrl.isNullOrBlank()) &&
            (now - cached.fetchedAt) < maxAgeMs
        ) {
            return@withContext false
        }

        loadModelCard(cleanQuery) { /* Background warm-up into Room */ }
        true
    }

    suspend fun loadModelCard(
        rawQuery: String,
        onStateUpdate: (GsmArenaModelCardState) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanQuery = rawQuery.trim()
        val searchPageUrl = buildSearchPageUrl(cleanQuery)
        if (cleanQuery.length < 2) {
            onStateUpdate(
                GsmArenaModelCardState(
                    query = cleanQuery,
                    displayModelName = cleanQuery,
                    isLoading = false,
                    gsmArenaSearchUrl = searchPageUrl,
                    showViewOnGsmArenaButton = true
                )
            )
            return@withContext
        }

        val queryKey = normalizeIgnoreCaseAndSpaces(stripNetworkTags(cleanQuery))
        val canonicalKey = normalizeWithoutBrandPrefix(cleanQuery)
        val initialBrand = extractLeadingBrandDisplay(cleanQuery)
        val initialType = inferDeviceTypeLabel(cleanQuery, null)

        // 1. Check permanent device cache for previously SUCCEEDED lookups (never caches failures)
        val cachedFirst = findCachedExactMatch(cleanQuery, queryKey, canonicalKey)
        if (cachedFirst != null && (cachedFirst.hasAnySpecs() || !cachedFirst.photoUrl.isNullOrBlank())) {
            val cachedPhotoUri = cachedFirst.photoUrl?.takeIf { it.isNotBlank() }
                ?: existingLocalPhotoUri(cachedFirst.localImagePath, cachedFirst.deviceUrl)
            safeLogI(
                "Cache hit for \"$cleanQuery\" -> model=\"${cachedFirst.modelName}\" photoUri=${cachedPhotoUri ?: "<none>"}"
            )
            onStateUpdate(
                GsmArenaModelCardState(
                    query = cleanQuery,
                    displayModelName = cachedFirst.modelName.ifBlank { cleanQuery },
                    displayBrand = cachedFirst.brand.ifBlank { initialBrand },
                    deviceTypeLabel = cachedFirst.deviceType.ifBlank { initialType },
                    isLoading = false,
                    photoUri = cachedPhotoUri,
                    specs = cachedFirst.toSpecs(),
                    gsmArenaSearchUrl = searchPageUrl,
                    showViewOnGsmArenaButton = cachedPhotoUri.isNullOrBlank()
                )
            )
            return@withContext
        }

        // Emit subtle loading state while fetching in background (never blocks match list)
        onStateUpdate(
            GsmArenaModelCardState(
                query = cleanQuery,
                displayModelName = cleanQuery,
                displayBrand = initialBrand,
                deviceTypeLabel = initialType,
                isLoading = true,
                photoUri = null,
                specs = null,
                gsmArenaSearchUrl = searchPageUrl,
                showViewOnGsmArenaButton = false
            )
        )

        // 2. Execute GSMArena requests strictly one at a time
        singleRequestMutex.withLock {
            currentCoroutineContext().ensureActive()

            val cachedSecond = findCachedExactMatch(cleanQuery, queryKey, canonicalKey)
            if (cachedSecond != null && (cachedSecond.hasAnySpecs() || !cachedSecond.photoUrl.isNullOrBlank())) {
                val cachedPhotoUri = cachedSecond.photoUrl?.takeIf { it.isNotBlank() }
                    ?: existingLocalPhotoUri(cachedSecond.localImagePath, cachedSecond.deviceUrl)
                onStateUpdate(
                    GsmArenaModelCardState(
                        query = cleanQuery,
                        displayModelName = cachedSecond.modelName.ifBlank { cleanQuery },
                        displayBrand = cachedSecond.brand.ifBlank { initialBrand },
                        deviceTypeLabel = cachedSecond.deviceType.ifBlank { initialType },
                        isLoading = false,
                        photoUri = cachedPhotoUri,
                        specs = cachedSecond.toSpecs(),
                        gsmArenaSearchUrl = searchPageUrl,
                        showViewOnGsmArenaButton = cachedPhotoUri.isNullOrBlank()
                    )
                )
                return@withLock
            }

            safeLogI("Search URL: $searchPageUrl | query=\"$cleanQuery\"")
            val searchOutcome = searchExactDeviceOnGsmArena(cleanQuery, searchPageUrl)
            currentCoroutineContext().ensureActive()

            val parsedPage: ParsedGsmArenaPage? = when (searchOutcome) {
                is SearchMatchOutcome.DirectPage -> searchOutcome.parsed
                is SearchMatchOutcome.ResultLink -> {
                    fetchAndParseDevicePage(
                        deviceUrl = searchOutcome.deviceUrl,
                        userQuery = cleanQuery
                    )
                }
                is SearchMatchOutcome.NotMatchedOrBlocked -> {
                    safeLogW(
                        "Lookup ended without match (NOT cached): blocked=${searchOutcome.blocked} reason=${searchOutcome.reason} url=$searchPageUrl"
                    )
                    null
                }
            }

            // Do NOT cache failed lookups (network error, verification/block page, or no exact match)
            if (parsedPage == null || (!parsedPage.specs.hasAnySpecs() && parsedPage.photoUrl.isNullOrBlank())) {
                onStateUpdate(
                    GsmArenaModelCardState(
                        query = cleanQuery,
                        displayModelName = cleanQuery,
                        displayBrand = initialBrand,
                        deviceTypeLabel = initialType,
                        isLoading = false,
                        photoUri = null,
                        specs = null,
                        gsmArenaSearchUrl = searchPageUrl,
                        showViewOnGsmArenaButton = true
                    )
                )
                return@withLock
            }

            val resolvedPhotoUrl = parsedPage.photoUrl?.takeIf { it.isNotBlank() }
            safeLogI(
                "Resolved GSMArena page: title=\"${parsedPage.modelName}\" deviceUrl=${parsedPage.deviceUrl} imageUrl=${resolvedPhotoUrl ?: "<none>"} specSections=${parsedPage.specs.fullSpecs.size}"
            )

            val resolvedCanonicalKey = normalizeWithoutBrandPrefix(
                value = parsedPage.modelName,
                explicitBrand = parsedPage.brand
            ).ifBlank { canonicalKey }

            val entity = GsmArenaModelCardEntity(
                queryKey = queryKey,
                canonicalModelKey = resolvedCanonicalKey,
                deviceUrl = parsedPage.deviceUrl,
                modelName = parsedPage.modelName,
                brand = parsedPage.brand,
                deviceType = parsedPage.deviceType,
                screenSize = parsedPage.specs.screenSize,
                dimensions = parsedPage.specs.dimensions,
                resolution = parsedPage.specs.resolution,
                displayType = parsedPage.specs.displayType,
                launchDate = parsedPage.specs.launchDate,
                chipset = parsedPage.specs.chipset,
                memory = parsedPage.specs.memory,
                battery = parsedPage.specs.battery,
                photoUrl = resolvedPhotoUrl,
                localImagePath = null,
                fullSpecsJson = serializeSpecSections(parsedPage.specs.fullSpecs),
                fetchedAt = System.currentTimeMillis()
            )
            saveToPermanentCaches(entity)

            onStateUpdate(
                GsmArenaModelCardState(
                    query = cleanQuery,
                    displayModelName = entity.modelName.ifBlank { cleanQuery },
                    displayBrand = entity.brand.ifBlank { initialBrand },
                    deviceTypeLabel = entity.deviceType.ifBlank { initialType },
                    isLoading = false,
                    photoUri = resolvedPhotoUrl,
                    specs = entity.toSpecs(),
                    gsmArenaSearchUrl = searchPageUrl,
                    showViewOnGsmArenaButton = resolvedPhotoUrl.isNullOrBlank()
                )
            )
        }
    }

    private suspend fun findCachedExactMatch(
        rawQuery: String,
        queryKey: String,
        canonicalKey: String
    ): GsmArenaModelCardEntity? {
        memoryCache.get(queryKey)?.let { hit ->
            if (isExactModelMatch(rawQuery, hit.modelName, hit.brand)) return hit
        }
        if (canonicalKey.isNotBlank()) {
            memoryCache.get(canonicalKey)?.let { hit ->
                if (isExactModelMatch(rawQuery, hit.modelName, hit.brand)) return hit
            }
        }
        val dbHit = dao.findByQueryOrCanonicalKey(queryKey, canonicalKey) ?: return null
        if (!dbHit.hasAnySpecs() && dbHit.photoUrl.isNullOrBlank()) return null
        if (!isExactModelMatch(rawQuery, dbHit.modelName, dbHit.brand)) return null
        memoryCache.put(queryKey, dbHit)
        if (canonicalKey.isNotBlank()) memoryCache.put(canonicalKey, dbHit)
        return dbHit
    }

    private suspend fun saveToPermanentCaches(entity: GsmArenaModelCardEntity) {
        if (!entity.hasAnySpecs() && entity.photoUrl.isNullOrBlank()) return
        memoryCache.put(entity.queryKey, entity)
        if (entity.canonicalModelKey.isNotBlank()) {
            memoryCache.put(entity.canonicalModelKey, entity)
        }
        dao.upsert(entity)
    }

    private suspend fun searchExactDeviceOnGsmArena(
        userQuery: String,
        searchUrl: String
    ): SearchMatchOutcome {
        return when (val fetched = executeHtmlGet(searchUrl, referer = GSM_BASE)) {
            is FetchResult.Failed -> {
                SearchMatchOutcome.NotMatchedOrBlocked(
                    blocked = fetched.blockedOrRateLimited,
                    reason = fetched.reason
                )
            }
            is FetchResult.Ok -> {
                val (finalUrl, html) = fetched.data
                val doc = Jsoup.parse(html, finalUrl.ifBlank { searchUrl })

                // Step 1: If res.php3?sSearch= redirected straight to a phone page, use that page
                if (isPhoneSpecPageDocument(doc)) {
                    val parsed = parseDevicePageDocument(doc, finalUrl)
                    safeLogI(
                        "Direct redirect to phone page: title=\"${parsed?.modelName}\" url=$finalUrl imageUrl=${parsed?.photoUrl ?: "<none>"}"
                    )
                    return if (parsed != null && isExactModelMatch(userQuery, parsed.modelName, parsed.brand)) {
                        SearchMatchOutcome.DirectPage(parsed)
                    } else {
                        SearchMatchOutcome.NotMatchedOrBlocked(
                            blocked = false,
                            reason = "Direct redirected page '${parsed?.modelName}' did not exact-match '$userQuery'"
                        )
                    }
                }

                // Step 2: Otherwise read results from div.makers ul li a and open ONLY an exact match
                val resultEntries = extractMakerLinksFromSearchDoc(doc)
                safeLogI(
                    "Search results (div.makers ul li a) [${resultEntries.size}]: ${resultEntries.take(15).map { it.second }}"
                )

                val match = selectExactLinkFromSearchDoc(userQuery, doc)
                if (match != null) {
                    safeLogI(
                        "Exact match selected for \"$userQuery\" -> name=\"${match.second}\" url=${match.first}"
                    )
                    SearchMatchOutcome.ResultLink(deviceUrl = match.first, modelName = match.second)
                } else {
                    SearchMatchOutcome.NotMatchedOrBlocked(
                        blocked = false,
                        reason = if (resultEntries.isEmpty()) {
                            "0 div.makers ul li a results returned"
                        } else {
                            "No exact model match in ${resultEntries.size} results"
                        }
                    )
                }
            }
        }
    }

    private suspend fun fetchAndParseDevicePage(
        deviceUrl: String,
        userQuery: String
    ): ParsedGsmArenaPage? {
        return when (val fetched = executeHtmlGet(deviceUrl, referer = GSM_BASE)) {
            is FetchResult.Failed -> {
                safeLogW("Device page fetch failed (${fetched.reason}) for $deviceUrl")
                null
            }
            is FetchResult.Ok -> {
                val (finalUrl, html) = fetched.data
                val doc = Jsoup.parse(html, finalUrl.ifBlank { deviceUrl })
                val parsed = parseDevicePageDocument(doc, finalUrl.ifBlank { deviceUrl })
                safeLogI(
                    "Parsed device page \"$finalUrl\" -> h1=\"${parsed?.modelName}\" imageUrl=${parsed?.photoUrl ?: "<none>"} tables=${parsed?.specs?.fullSpecs?.size ?: 0}"
                )
                if (parsed == null) return null
                if (!isExactModelMatch(userQuery, parsed.modelName, parsed.brand)) {
                    safeLogW("Rejected non-exact GSMArena page '${parsed.modelName}' for '$userQuery'")
                    return null
                }
                parsed
            }
        }
    }

    private suspend fun executeHtmlGet(
        url: String,
        referer: String
    ): FetchResult<Pair<String, String>> {
        val retryDelays = NetworkHelper.DEFAULT_RETRY_DELAYS_MS
        val maxAttempts = 1 + retryDelays.size
        var lastReason = "Network error"

        for (attempt in 0 until maxAttempts) {
            currentCoroutineContext().ensureActive()
            val isRetry = attempt > 0
            val baseReq = buildGsmRequest(url, referer)
            val attemptReq = if (isRetry) {
                baseReq.newBuilder().header("Connection", "close").build()
            } else {
                baseReq
            }
            val attemptClient = if (isRetry) {
                NetworkHelper.evictIdleConnections()
                client.newBuilder()
                    .connectionPool(ConnectionPool(0, 1L, TimeUnit.MILLISECONDS))
                    .build()
            } else {
                client
            }

            try {
                var shouldRetryStatus = false
                val outcome = executeCancellable(attemptClient, attemptReq) { resp ->
                    val httpStatus = resp.code
                    val finalUrl = normalizeAbsoluteGsmUrl(resp.request.url.toString()).ifBlank { url }
                    val html = resp.body?.string().orEmpty()
                    val pageTitle = extractHtmlTitle(html)

                    safeLogI(
                        "GSMArena HTTP $httpStatus | title=\"$pageTitle\" | finalUrl=$finalUrl | bytes=${html.length}"
                    )

                    val blockedByStatus = httpStatus == 401 || httpStatus == 403 || httpStatus == 429 || httpStatus == 503
                    val blockedByContent = isBlockedOrTurnstileHtml(html, pageTitle)

                    if (blockedByStatus || blockedByContent) {
                        safeLogW(
                            "GSMArena verification/block page detected (NOT bypassed): HTTP $httpStatus | title=\"$pageTitle\" | url=$finalUrl"
                        )
                        return@executeCancellable FetchResult.Failed(
                            blockedOrRateLimited = true,
                            reason = "Blocked/verification page (HTTP $httpStatus, title=\"$pageTitle\")"
                        )
                    }

                    if (!resp.isSuccessful) {
                        if (httpStatus in setOf(408, 500, 502, 504) && attempt < maxAttempts - 1) {
                            shouldRetryStatus = true
                            lastReason = "HTTP $httpStatus (title=\"$pageTitle\")"
                            return@executeCancellable null
                        }
                        safeLogW("GSMArena HTTP $httpStatus (unsuccessful) | title=\"$pageTitle\" | url=$finalUrl")
                        return@executeCancellable FetchResult.Failed(
                            blockedOrRateLimited = false,
                            reason = "HTTP $httpStatus (title=\"$pageTitle\")"
                        )
                    }

                    if (html.isBlank()) {
                        return@executeCancellable FetchResult.Failed(
                            blockedOrRateLimited = false,
                            reason = "Empty HTML body (HTTP $httpStatus)"
                        )
                    }

                    FetchResult.Ok(finalUrl to html)
                }

                if (outcome != null) {
                    return outcome
                }
                if (shouldRetryStatus && attempt < retryDelays.size) {
                    delay(retryDelays[attempt])
                    continue
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastReason = t.message ?: "Network error"
                safeLogW("HTTP error on $url (attempt ${attempt + 1}/$maxAttempts): ${t.javaClass.simpleName}: $lastReason")
                if (attempt < retryDelays.size) {
                    delay(retryDelays[attempt])
                    continue
                }
            }
        }

        return FetchResult.Failed(
            blockedOrRateLimited = false,
            reason = lastReason
        )
    }

    private suspend fun <T> executeCancellable(
        httpClient: OkHttpClient,
        request: Request,
        handler: (Response) -> T
    ): T = suspendCancellableCoroutine { cont ->
        val call = httpClient.newCall(request)
        cont.invokeOnCancellation {
            call.cancel()
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isCancelled) return
                cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use(handler)
                    if (!cont.isCancelled) {
                        cont.resume(result)
                    }
                } catch (t: Throwable) {
                    if (!cont.isCancelled) {
                        cont.resumeWithException(t)
                    }
                }
            }
        })
    }

    private fun existingLocalPhotoUri(storedPath: String?, deviceUrl: String): String? {
        if (!storedPath.isNullOrBlank()) {
            val f = File(storedPath)
            if (f.exists() && f.length() > 0L) return "file://${f.absolutePath}"
        }
        if (imagesDir.exists()) {
            val fallback = imageFileForDevice(deviceUrl)
            if (fallback.exists() && fallback.length() > 0L) return "file://${fallback.absolutePath}"
        }
        return null
    }

    private fun imageFileForDevice(deviceUrl: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(deviceUrl.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(imagesDir, "gsm_$digest.img")
    }

    private fun GsmArenaModelCardEntity.toSpecs(): GsmArenaModelCardSpecs = GsmArenaModelCardSpecs(
        deviceUrl = deviceUrl,
        modelName = modelName,
        brand = brand,
        deviceType = deviceType,
        screenSize = screenSize,
        dimensions = dimensions,
        resolution = resolution,
        displayType = displayType,
        launchDate = launchDate,
        chipset = chipset,
        memory = memory,
        battery = battery,
        fullSpecs = deserializeSpecSections(fullSpecsJson)
    )

    companion object {
        private const val DEFAULT_PREFETCH_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L

        @Volatile
        private var instance: GsmArenaModelCardRepository? = null

        fun getInstance(context: Context): GsmArenaModelCardRepository {
            return instance ?: synchronized(this) {
                instance ?: GsmArenaModelCardRepository(context.applicationContext).also { instance = it }
            }
        }

        private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
        private val TITLE_TAG_REGEX = Regex(
            """<title[^>]*>(.*?)</title>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val NETWORK_TAG_REGEX = Regex(
            """(?i)(?:^|[\s\-/(])(?:4g\s*/\s*5g|5g\s*/\s*4g|5g|4g)(?=$|[\s\-/)])"""
        )
        private val EMPTY_PARENS_REGEX = Regex("""\(\s*\)""")
        private val NON_DEVICE_HREF_REGEX = Regex(
            """(?i)(news|reviews|makers|search|glossary|compare|contact|privacy|terms|tipus|deals|coverage|network-bands|rumored|piccmp|vidcmp|battery-test)"""
        )
        private val TRAILING_INCHES_PARENS_REGEX = Regex("""\s*\([^)]*\bin\)\s*$""", RegexOption.IGNORE_CASE)
        private val TABLET_REGEX = Regex(
            """(?i)\b(ipad|tablet|matepad|mediapad|surface|pad\s+[a-z0-9]|pad$|tab\s+[a-z0-9]|tab$)\b"""
        )

        private fun safeLogI(message: String) {
            try {
                Log.i(GSM_CARD_TAG, message)
            } catch (_: Throwable) {
                // Unit test JVM without Android Log mock
            }
        }

        private fun safeLogW(message: String) {
            try {
                Log.w(GSM_CARD_TAG, message)
            } catch (_: Throwable) {
                // Unit test JVM without Android Log mock
            }
        }

        fun buildSearchPageUrl(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            return "${GSM_BASE}res.php3?sSearch=$encoded"
        }

        private fun buildGsmRequest(url: String, referer: String): Request = Request.Builder()
            .url(url)
            .header("User-Agent", GSM_CARD_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", referer)
            .build()

        internal fun stripNetworkTags(value: String): String {
            val normalizedOnePlus = value.replace(Regex("""(?i)(?:^|\s)1\+(?=\s|$)"""), " OnePlus ")
            return normalizedOnePlus
                .replace(NETWORK_TAG_REGEX, " ")
                .replace(EMPTY_PARENS_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }

        fun normalizeIgnoreCaseAndSpaces(value: String): String =
            BrandNormalization.compactIgnoreSpaces(value)

        fun extractLeadingBrandAndRemainder(
            value: String,
            explicitBrand: String? = null
        ): Pair<String?, String> {
            val id = BrandNormalization.parseIdentity(stripNetworkTags(value), explicitBrand)
            return id.brand to id.strippedCompact
        }

        fun normalizeWithoutBrandPrefix(value: String, explicitBrand: String? = null): String =
            BrandNormalization.parseIdentity(stripNetworkTags(value), explicitBrand).strippedCompact

        fun extractLeadingBrandDisplay(value: String): String =
            BrandNormalization.formatBrandDisplay(BrandNormalization.parseIdentity(stripNetworkTags(value)))

        /**
         * Strict exact model matching ignoring case, spaces, brand/compound-brand prefixes,
         * and 4G/5G tags (e.g. `Vivo T5` == `vivo T5 5G`, `CMF Phone 2 Pro` == `Nothing CMF Phone 2 Pro`,
         * `Galaxy S24` == `Samsung Galaxy S24 5G`), while strictly separating variants
         * (`T5` != `T5x`, `V80` != `V80 FE`, `V80` != `V80 Lite`) and conflicting brands.
         */
        fun isExactModelMatch(
            userQuery: String,
            candidateName: String,
            candidateBrand: String? = null
        ): Boolean {
            val qId = BrandNormalization.parseIdentity(stripNetworkTags(userQuery))
            val cId = BrandNormalization.parseIdentity(stripNetworkTags(candidateName), candidateBrand)
            return BrandNormalization.isExactMatch(qId, cId)
        }

        internal fun extractHtmlTitle(html: String): String {
            if (html.isBlank()) return ""
            val raw = TITLE_TAG_REGEX.find(html)?.groupValues?.getOrNull(1).orEmpty()
            return Jsoup.parse(raw).text().replace(MULTI_SPACE_REGEX, " ").trim()
        }

        internal fun isBlockedOrTurnstileHtml(html: String, pageTitle: String = extractHtmlTitle(html)): Boolean {
            val lower = html.lowercase(Locale.ROOT)
            val titleLower = pageTitle.lowercase(Locale.ROOT)
            return titleLower.contains("turnstile") ||
                titleLower.contains("just a moment") ||
                titleLower.contains("attention required") ||
                titleLower.contains("access denied") ||
                titleLower.contains("too many requests") ||
                titleLower.contains("verify") ||
                titleLower.contains("captcha") ||
                lower.contains("turnstile check") ||
                lower.contains("challenges.cloudflare.com") ||
                lower.contains("cf-turnstile") ||
                lower.contains("<title>just a moment") ||
                lower.contains("verify you are human") ||
                lower.contains("you are being rate limited")
        }

        internal fun isPhoneSpecPageDocument(doc: Document): Boolean {
            if (doc.selectFirst("div.makers ul li a") != null) return false
            return doc.selectFirst("div#specs-list") != null ||
                doc.selectFirst("div.specs-photo-main") != null ||
                doc.selectFirst("h1.specs-phone-name-title") != null
        }

        internal fun extractMakerLinksFromSearchDoc(doc: Document): List<Pair<String, String>> {
            val anchors = doc.select("div.makers ul li a")
            val out = ArrayList<Pair<String, String>>(anchors.size)
            for (a in anchors) {
                val rawHref = a.attr("href").trim()
                if (rawHref.isBlank() || rawHref.startsWith("#") || !rawHref.contains(".php")) continue
                if (NON_DEVICE_HREF_REGEX.containsMatchIn(rawHref)) continue

                val labelEl = a.selectFirst("strong span")
                    ?: a.selectFirst("span")
                    ?: a.selectFirst("strong")
                    ?: a
                val normalizedName = Jsoup.parse(labelEl.html().replace(BR_TAG_REGEX, " "))
                    .text()
                    .replace(MULTI_SPACE_REGEX, " ")
                    .trim()
                if (normalizedName.length < 2) continue

                val fullUrl = normalizeAbsoluteGsmUrl(
                    a.absUrl("href").ifBlank { rawHref }
                )
                if (fullUrl.isNotBlank()) {
                    out.add(fullUrl to normalizedName)
                }
            }
            return out
        }

        internal fun extractResultNamesFromSearchDoc(doc: Document): List<String> =
            extractMakerLinksFromSearchDoc(doc).map { it.second }

        private val RELEASE_YEAR_REGEX = Regex("""\b(201\d|202\d)\b""")
        private val GSM_URL_ID_REGEX = Regex("""-(\d{3,6})\.php""", RegexOption.IGNORE_CASE)
        private val EXPLICIT_5G_REGEX = Regex("""(?i)\b5g\b""")
        private val EXPLICIT_4G_REGEX = Regex("""(?i)\b4g\b""")

        /**
         * Guards against showing an older-generation phone's photo/specs (e.g. 2021 Vivo Y32)
         * when looking up a newly launched phone sharing the base name (e.g. 2026 Vivo Y32 5G).
         */
        internal fun isCompatibleLaunchYear(
            expectedLaunchYear: Int?,
            candidateLaunchDate: String?,
            candidateName: String = ""
        ): Boolean {
            if (expectedLaunchYear == null || expectedLaunchYear < 2018) return true
            val candidateYear = candidateLaunchDate?.let { RELEASE_YEAR_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
                ?: RELEASE_YEAR_REGEX.find(candidateName)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: return true
            return candidateYear >= expectedLaunchYear - 1
        }

        /**
         * Reads results from `div.makers ul li a` and returns the best exact match for [userQuery]:
         * strongly prefers matching explicit 5G/4G generation (so `Vivo Y32 5G` beats `vivo Y32`)
         * and newest GSMArena release ID among ties. Never falls back to a non-matching result.
         */
        internal fun selectExactLinkFromSearchDoc(
            userQuery: String,
            doc: Document
        ): Pair<String, String>? {
            val entries = extractMakerLinksFromSearchDoc(doc)
            val exact = entries.filter { (_, name) -> isExactModelMatch(userQuery, name) }
            if (exact.isEmpty()) return null
            if (exact.size == 1) return exact[0]

            val queryHas5G = EXPLICIT_5G_REGEX.containsMatchIn(userQuery)
            val queryHas4G = EXPLICIT_4G_REGEX.containsMatchIn(userQuery)

            return exact.sortedWith(
                compareByDescending<Pair<String, String>> { (_, name) ->
                    when {
                        queryHas5G && EXPLICIT_5G_REGEX.containsMatchIn(name) -> 2
                        queryHas4G && EXPLICIT_4G_REGEX.containsMatchIn(name) -> 2
                        queryHas5G && EXPLICIT_4G_REGEX.containsMatchIn(name) -> -1
                        queryHas4G && EXPLICIT_5G_REGEX.containsMatchIn(name) -> -1
                        !queryHas5G && !queryHas4G &&
                            !EXPLICIT_5G_REGEX.containsMatchIn(name) &&
                            !EXPLICIT_4G_REGEX.containsMatchIn(name) -> 1
                        else -> 0
                    }
                }.thenByDescending { (url, _) ->
                    GSM_URL_ID_REGEX.find(url)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                }
            ).firstOrNull()
        }

        /**
         * Parses every `table` in `div#specs-list`:
         * - Category: `th`
         * - Spec name: `td.ttl`
         * - Spec value: `td.nfo`
         */
        internal fun parseFullSpecsFromSpecsList(doc: Document): List<GsmArenaSpecSection> {
            val tables = doc.select("div#specs-list table")
            if (tables.isEmpty()) return emptyList()

            val sections = ArrayList<GsmArenaSpecSection>(tables.size)
            for (table in tables) {
                val category = table.selectFirst("th")
                    ?.text()
                    ?.replace('\u00A0', ' ')
                    ?.replace(MULTI_SPACE_REGEX, " ")
                    ?.trim()
                    .orEmpty()
                    .ifBlank { "General" }

                val rows = ArrayList<GsmArenaSpecRow>()
                for (tr in table.select("tr")) {
                    val rawName = tr.selectFirst("td.ttl")
                        ?.text()
                        ?.replace('\u00A0', ' ')
                        ?.replace(MULTI_SPACE_REGEX, " ")
                        ?.trim()
                        .orEmpty()
                    val rawValue = tr.selectFirst("td.nfo")
                        ?.text()
                        ?.replace('\u00A0', ' ')
                        ?.replace(MULTI_SPACE_REGEX, " ")
                        ?.trim()
                        .orEmpty()

                    val cleanedValue = cleanSpecText(rawValue) ?: continue
                    if (rawName.isNotEmpty()) {
                        rows.add(GsmArenaSpecRow(name = rawName, value = cleanedValue))
                    } else if (rows.isNotEmpty()) {
                        // Continuation row (GSMArena uses &nbsp; in td.ttl for multi-line values)
                        val prev = rows.removeAt(rows.lastIndex)
                        rows.add(prev.copy(value = "${prev.value}\n$cleanedValue"))
                    }
                }
                if (rows.isNotEmpty()) {
                    sections.add(GsmArenaSpecSection(category = category, rows = rows))
                }
            }
            return sections
        }

        private fun findTableSpec(
            sections: List<GsmArenaSpecSection>,
            categoryKeyword: String,
            rowNameKeyword: String
        ): String? {
            val section = sections.firstOrNull {
                it.category.equals(categoryKeyword, ignoreCase = true) ||
                    it.category.contains(categoryKeyword, ignoreCase = true)
            } ?: return null
            val row = section.rows.firstOrNull {
                it.name.equals(rowNameKeyword, ignoreCase = true) ||
                    it.name.contains(rowNameKeyword, ignoreCase = true)
            } ?: return null
            return cleanSpecText(row.value.substringBefore('\n'))
        }

        internal fun parseDevicePageDocument(
            doc: Document,
            deviceUrl: String
        ): ParsedGsmArenaPage? {
            // Step 3: Title from h1
            val title = (
                doc.selectFirst("h1.specs-phone-name-title")
                    ?: doc.selectFirst("h1[data-spec=modelname]")
                    ?: doc.selectFirst("h1")
                )?.text()
                ?.replace(MULTI_SPACE_REGEX, " ")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: return null

            val brand = extractLeadingBrandDisplay(title).ifBlank {
                title.substringBefore(' ').takeIf { title.contains(' ') }.orEmpty()
            }
            val deviceType = inferDeviceTypeLabel(title, brand)

            // Step 4: Photo from div.specs-photo-main img
            val imgEl = doc.selectFirst("div.specs-photo-main img")
                ?: doc.selectFirst("div.specs-photo-main a img")
            val rawPhoto = listOfNotNull(
                imgEl?.absUrl("src")?.trim(),
                imgEl?.attr("src")?.trim(),
                imgEl?.absUrl("data-src")?.trim(),
                imgEl?.attr("data-src")?.trim(),
                imgEl?.absUrl("data-lazy-src")?.trim(),
                imgEl?.attr("data-lazy-src")?.trim()
            ).firstOrNull { it.isNotBlank() && !it.startsWith("data:", ignoreCase = true) }.orEmpty()
            val photoUrl = normalizeAbsoluteGsmUrl(rawPhoto).takeIf { it.isNotBlank() }

            // Step 5: Every table in div#specs-list (th category, td.ttl name, td.nfo value)
            val fullSpecs = parseFullSpecsFromSpecsList(doc)

            val rawScreenSize = findTableSpec(fullSpecs, "Display", "Size")
                ?: cleanSpecText(doc.selectFirst("[data-spec=displaysize]")?.text())
            val screenSize = formatConciseScreenSize(rawScreenSize)

            val rawDimensions = findTableSpec(fullSpecs, "Body", "Dimensions")
                ?: cleanSpecText(doc.selectFirst("[data-spec=dimensions]")?.text())
            val dimensions = formatConciseDimensions(rawDimensions)

            val resolution = findTableSpec(fullSpecs, "Display", "Resolution")
                ?: cleanSpecText(doc.selectFirst("[data-spec=displayresolution]")?.text())

            val displayType = findTableSpec(fullSpecs, "Display", "Type")
                ?: cleanSpecText(doc.selectFirst("[data-spec=displaytype]")?.text())

            val launchDate = extractLaunchDate(
                statusText = findTableSpec(fullSpecs, "Launch", "Status")
                    ?: cleanSpecText(doc.selectFirst("[data-spec=status]")?.text()),
                releasedHlText = cleanSpecText(doc.selectFirst("[data-spec=released-hl]")?.text()),
                announcedText = findTableSpec(fullSpecs, "Launch", "Announced")
                    ?: cleanSpecText(doc.selectFirst("[data-spec=year]")?.text())
            )

            val chipset = findTableSpec(fullSpecs, "Platform", "Chipset")
                ?: cleanSpecText(doc.selectFirst("[data-spec=chipset]")?.text())

            val memory = findTableSpec(fullSpecs, "Memory", "Internal")
                ?: cleanSpecText(doc.selectFirst("[data-spec=internalmemory]")?.text())

            val battery = findTableSpec(fullSpecs, "Battery", "Type")
                ?: cleanSpecText(
                    doc.selectFirst("[data-spec=batdescription1], [data-spec=batdescription], [data-spec=batsize-hl]")?.text()
                )

            val specs = GsmArenaModelCardSpecs(
                deviceUrl = deviceUrl,
                modelName = title,
                brand = brand,
                deviceType = deviceType,
                screenSize = screenSize,
                dimensions = dimensions,
                resolution = resolution,
                displayType = displayType,
                launchDate = launchDate,
                chipset = chipset,
                memory = memory,
                battery = battery,
                fullSpecs = fullSpecs
            )

            return ParsedGsmArenaPage(
                deviceUrl = deviceUrl,
                modelName = title,
                brand = brand,
                deviceType = deviceType,
                photoUrl = photoUrl,
                specs = specs
            )
        }

        internal fun serializeSpecSections(sections: List<GsmArenaSpecSection>): String {
            if (sections.isEmpty()) return "[]"
            return try {
                val arr = JSONArray()
                for (section in sections) {
                    val rowsArr = JSONArray()
                    for (row in section.rows) {
                        rowsArr.put(
                            JSONObject().apply {
                                put("name", row.name)
                                put("value", row.value)
                            }
                        )
                    }
                    arr.put(
                        JSONObject().apply {
                            put("category", section.category)
                            put("rows", rowsArr)
                        }
                    )
                }
                arr.toString()
            } catch (_: Throwable) {
                "[]"
            }
        }

        internal fun deserializeSpecSections(rawJson: String?): List<GsmArenaSpecSection> {
            if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
            return try {
                val arr = JSONArray(rawJson)
                val sections = ArrayList<GsmArenaSpecSection>(arr.length())
                for (i in 0 until arr.length()) {
                    val sectionObj = arr.optJSONObject(i) ?: continue
                    val category = sectionObj.optString("category", "")
                    val rowsArr = sectionObj.optJSONArray("rows") ?: continue
                    val rows = ArrayList<GsmArenaSpecRow>(rowsArr.length())
                    for (j in 0 until rowsArr.length()) {
                        val rowObj = rowsArr.optJSONObject(j) ?: continue
                        val name = rowObj.optString("name", "")
                        val value = rowObj.optString("value", "")
                        if (name.isNotBlank() || value.isNotBlank()) {
                            rows.add(GsmArenaSpecRow(name = name, value = value))
                        }
                    }
                    if (rows.isNotEmpty()) {
                        sections.add(GsmArenaSpecSection(category = category, rows = rows))
                    }
                }
                sections
            } catch (_: Throwable) {
                emptyList()
            }
        }

        /**
         * Pure JVM/OkHttp+Jsoup execution of the exact 5-step lookup pipeline for live diagnostics
         * and unit test verification (never bypasses verification/block pages).
         */
        internal fun runLiveLookup(
            query: String,
            httpClient: OkHttpClient = OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(GSM_CARD_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(GSM_CARD_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        ): GsmArenaLiveLookupReport {
            val searchUrl = buildSearchPageUrl(query)
            val searchSnap = fetchSnapshotSync(httpClient, searchUrl, referer = GSM_BASE)
            if (searchSnap.error != null || searchSnap.isBlockedOrVerification || searchSnap.httpStatus !in 200..299) {
                return GsmArenaLiveLookupReport(
                    query = query,
                    searchSnapshot = searchSnap,
                    wasDirectRedirect = false,
                    makerResults = emptyList(),
                    matchedLink = null,
                    deviceSnapshot = null,
                    parsedPage = null
                )
            }

            val searchDoc = Jsoup.parse(searchSnap.html, searchSnap.finalUrl.ifBlank { searchUrl })
            if (isPhoneSpecPageDocument(searchDoc)) {
                val parsed = parseDevicePageDocument(searchDoc, searchSnap.finalUrl)
                return GsmArenaLiveLookupReport(
                    query = query,
                    searchSnapshot = searchSnap,
                    wasDirectRedirect = true,
                    makerResults = emptyList(),
                    matchedLink = null,
                    deviceSnapshot = null,
                    parsedPage = parsed
                )
            }

            val makers = extractMakerLinksFromSearchDoc(searchDoc)
            val matched = selectExactLinkFromSearchDoc(query, searchDoc)
            if (matched == null) {
                return GsmArenaLiveLookupReport(
                    query = query,
                    searchSnapshot = searchSnap,
                    wasDirectRedirect = false,
                    makerResults = makers,
                    matchedLink = null,
                    deviceSnapshot = null,
                    parsedPage = null
                )
            }

            val deviceSnap = fetchSnapshotSync(httpClient, matched.first, referer = searchSnap.finalUrl.ifBlank { GSM_BASE })
            val parsed = if (deviceSnap.error == null && !deviceSnap.isBlockedOrVerification && deviceSnap.httpStatus in 200..299) {
                val deviceDoc = Jsoup.parse(deviceSnap.html, deviceSnap.finalUrl.ifBlank { matched.first })
                parseDevicePageDocument(deviceDoc, deviceSnap.finalUrl.ifBlank { matched.first })
            } else {
                null
            }

            return GsmArenaLiveLookupReport(
                query = query,
                searchSnapshot = searchSnap,
                wasDirectRedirect = false,
                makerResults = makers,
                matchedLink = matched,
                deviceSnapshot = deviceSnap,
                parsedPage = parsed
            )
        }

        private fun fetchSnapshotSync(
            httpClient: OkHttpClient,
            url: String,
            referer: String
        ): GsmArenaPageFetchSnapshot {
            return try {
                val req = buildGsmRequest(url, referer)
                httpClient.newCall(req).execute().use { resp ->
                    val status = resp.code
                    val finalUrl = normalizeAbsoluteGsmUrl(resp.request.url.toString()).ifBlank { url }
                    val html = resp.body?.string().orEmpty()
                    val title = extractHtmlTitle(html)
                    val blocked = status in setOf(401, 403, 429, 503) || isBlockedOrTurnstileHtml(html, title)
                    GsmArenaPageFetchSnapshot(
                        requestUrl = url,
                        finalUrl = finalUrl,
                        httpStatus = status,
                        pageTitle = title,
                        isBlockedOrVerification = blocked,
                        bodyLength = html.length,
                        html = html
                    )
                }
            } catch (t: Throwable) {
                GsmArenaPageFetchSnapshot(
                    requestUrl = url,
                    finalUrl = url,
                    httpStatus = -1,
                    pageTitle = "",
                    isBlockedOrVerification = false,
                    bodyLength = 0,
                    html = "",
                    error = "${t.javaClass.simpleName}: ${t.message}"
                )
            }
        }

        private fun cleanSpecText(raw: String?): String? {
            val cleaned = raw?.replace('\u00A0', ' ')?.replace(MULTI_SPACE_REGEX, " ")?.trim().orEmpty()
            if (cleaned.isEmpty() ||
                cleaned == "-" ||
                cleaned == "—" ||
                cleaned.equals("N/A", ignoreCase = true) ||
                cleaned.equals("null", ignoreCase = true)
            ) {
                return null
            }
            return cleaned
        }

        private fun formatConciseScreenSize(raw: String?): String? {
            val s = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val beforeComma = s.substringBefore(',').trim()
            return beforeComma.ifBlank { s }
        }

        private fun formatConciseDimensions(raw: String?): String? {
            val s = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val trimmedInches = s.replace(TRAILING_INCHES_PARENS_REGEX, "").trim()
            return trimmedInches.ifBlank { s }
        }

        private fun extractLaunchDate(
            statusText: String?,
            releasedHlText: String?,
            announcedText: String?
        ): String? {
            val yearRegex = Regex("""\b(19|20)\d{2}\b""")
            val statusClean = statusText
                ?.replace(Regex("""(?i)^Available\.\s*"""), "")
                ?.replace(Regex("""(?i)^Released\s+"""), "")
                ?.trim()
                ?.takeIf { it.isNotBlank() && yearRegex.containsMatchIn(it) }
            if (statusClean != null) return statusClean

            val hlClean = releasedHlText
                ?.replace(Regex("""(?i)^Released\s+"""), "")
                ?.trim()
                ?.takeIf { it.isNotBlank() && yearRegex.containsMatchIn(it) }
            if (hlClean != null) return hlClean

            return announcedText?.takeIf { it.isNotBlank() }
                ?: statusText?.takeIf { it.isNotBlank() }
        }

        private fun inferDeviceTypeLabel(name: String, brand: String?): String {
            if (TABLET_REGEX.containsMatchIn(name)) return "Tablet"
            if (brand?.equals("apple", ignoreCase = true) == true &&
                name.contains("ipad", ignoreCase = true)
            ) {
                return "Tablet"
            }
            return "Smartphone"
        }

        private fun normalizeAbsoluteGsmUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isBlank()) return ""
            return when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
                trimmed.startsWith("//") -> "https:$trimmed"
                else -> "${GSM_BASE.trimEnd('/')}/${trimmed.trimStart('/')}"
            }
        }
    }
}
