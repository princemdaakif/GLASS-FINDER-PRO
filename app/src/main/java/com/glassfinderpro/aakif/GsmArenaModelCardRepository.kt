package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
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
    "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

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
    val battery: String? = null
) {
    fun hasAnySpecs(): Boolean = listOf(
        screenSize,
        dimensions,
        resolution,
        displayType,
        launchDate,
        chipset,
        memory,
        battery
    ).any { !it.isNullOrBlank() }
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

/**
 * Reads GSMArena web pages directly with OkHttp + Jsoup (no API keys, tokens, or paid services):
 * - Search: `https://www.gsmarena.com/results.php3?sQuickSearch=yes&sName={encoded}`
 * - Logs search URL, HTTP status, result names (`.makers li a`), and image URL (`.specs-photo-main img`).
 * - Exact matching handles compound brand prefixes (`CMF Phone 2 Pro` == `Nothing CMF Phone 2 Pro`,
 *   `Redmi Note 13` == `Xiaomi Redmi Note 13`, `POCO X6` == `Xiaomi POCO X6`, `iQOO Z7` == `vivo iQOO Z7`,
 *   `Galaxy S24` == `Samsung Galaxy S24`, `Moto G54` == `Motorola Moto G54`) while keeping variants
 *   (`V80`, `V80 FE`, `V80 Lite`) strictly separate.
 * - Passes the resolved photo URL to Coil (which sends `User-Agent` and `Referer` headers) instead of
 *   double-downloading, and never caches failed or blocked lookups.
 * - Never attempts to bypass GSMArena blocks (e.g. Cloudflare Turnstile); shows "View on GSMArena".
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

        val queryKey = normalizeIgnoreCaseAndSpaces(cleanQuery)
        val canonicalKey = normalizeWithoutBrandPrefix(cleanQuery)
        val initialBrand = extractLeadingBrandDisplay(cleanQuery)
        val initialType = inferDeviceTypeLabel(cleanQuery, null)

        // 1. Check permanent device cache for previously SUCCEEDED lookups (never caches failures)
        val cachedFirst = findCachedExactMatch(cleanQuery, queryKey, canonicalKey)
        if (cachedFirst != null && cachedFirst.hasAnySpecs()) {
            val cachedPhotoUri = cachedFirst.photoUrl?.takeIf { it.isNotBlank() }
                ?: existingLocalPhotoUri(cachedFirst.localImagePath, cachedFirst.deviceUrl)
            Log.i(
                GSM_CARD_TAG,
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
                    showViewOnGsmArenaButton = false
                )
            )
            return@withContext
        }

        // Emit skeleton state while fetching in background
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

        // 2. Execute GSMArena requests strictly one at a time, only when user searches
        singleRequestMutex.withLock {
            currentCoroutineContext().ensureActive()

            val cachedSecond = findCachedExactMatch(cleanQuery, queryKey, canonicalKey)
            if (cachedSecond != null && cachedSecond.hasAnySpecs()) {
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
                        showViewOnGsmArenaButton = false
                    )
                )
                return@withLock
            }

            Log.i(GSM_CARD_TAG, "Search URL: $searchPageUrl | query=\"$cleanQuery\"")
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
                    Log.w(
                        GSM_CARD_TAG,
                        "Lookup ended without match (NOT cached): blocked=${searchOutcome.blocked} reason=${searchOutcome.reason} url=$searchPageUrl"
                    )
                    null
                }
            }

            // Do NOT cache failed lookups (network error, block/Turnstile, or no exact match)
            if (parsedPage == null || !parsedPage.specs.hasAnySpecs()) {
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
            Log.i(
                GSM_CARD_TAG,
                "Resolved GSMArena page: model=\"${parsedPage.modelName}\" deviceUrl=${parsedPage.deviceUrl} imageUrl=${resolvedPhotoUrl ?: "<none>"}"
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
                    showViewOnGsmArenaButton = false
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
        if (!dbHit.hasAnySpecs()) return null
        if (!isExactModelMatch(rawQuery, dbHit.modelName, dbHit.brand)) return null
        memoryCache.put(queryKey, dbHit)
        if (canonicalKey.isNotBlank()) memoryCache.put(canonicalKey, dbHit)
        return dbHit
    }

    private suspend fun saveToPermanentCaches(entity: GsmArenaModelCardEntity) {
        if (!entity.hasAnySpecs()) return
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

                // Handle direct redirect onto phone specification page
                if (doc.selectFirst("h1.specs-phone-name-title, h1[data-spec=modelname]") != null) {
                    val parsed = parseDevicePageDocument(doc, finalUrl)
                    Log.i(
                        GSM_CARD_TAG,
                        "Direct redirect device page: model=\"${parsed?.modelName}\" imageUrl=${parsed?.photoUrl ?: "<none>"}"
                    )
                    return if (parsed != null && isExactModelMatch(userQuery, parsed.modelName, parsed.brand)) {
                        SearchMatchOutcome.DirectPage(parsed)
                    } else {
                        SearchMatchOutcome.NotMatchedOrBlocked(
                            blocked = false,
                            reason = "Direct page '${parsed?.modelName}' did not exact-match '$userQuery'"
                        )
                    }
                }

                val resultNames = extractResultNamesFromSearchDoc(doc)
                Log.i(
                    GSM_CARD_TAG,
                    "Result names (.makers li a) [${resultNames.size}]: ${resultNames.take(15)}"
                )

                val match = selectExactLinkFromSearchDoc(userQuery, doc)
                if (match != null) {
                    Log.i(
                        GSM_CARD_TAG,
                        "Matched result for \"$userQuery\" -> name=\"${match.second}\" url=${match.first}"
                    )
                    SearchMatchOutcome.ResultLink(deviceUrl = match.first, modelName = match.second)
                } else {
                    SearchMatchOutcome.NotMatchedOrBlocked(
                        blocked = false,
                        reason = if (resultNames.isEmpty()) "0 .makers results returned" else "No exact model match in ${resultNames.size} results"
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
                Log.w(GSM_CARD_TAG, "Device page fetch failed (${fetched.reason}) for $deviceUrl")
                null
            }
            is FetchResult.Ok -> {
                val (finalUrl, html) = fetched.data
                val doc = Jsoup.parse(html, finalUrl.ifBlank { deviceUrl })
                val parsed = parseDevicePageDocument(doc, finalUrl.ifBlank { deviceUrl })
                Log.i(
                    GSM_CARD_TAG,
                    "Parsed device page \"$deviceUrl\" -> title=\"${parsed?.modelName}\" imageUrl=${parsed?.photoUrl ?: "<none>"}"
                )
                if (parsed == null) return null
                if (!isExactModelMatch(userQuery, parsed.modelName, parsed.brand)) {
                    Log.w(GSM_CARD_TAG, "Rejected non-exact GSMArena page '${parsed.modelName}' for '$userQuery'")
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
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", GSM_CARD_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", referer)
            .build()

        return try {
            executeCancellable(req) { resp ->
                val httpStatus = resp.code
                val finalUrl = normalizeAbsoluteGsmUrl(resp.request.url.toString()).ifBlank { url }
                if (httpStatus == 401 || httpStatus == 403 || httpStatus == 429 || httpStatus == 503) {
                    Log.w(GSM_CARD_TAG, "HTTP $httpStatus (blocked/rate-limited) | url=$finalUrl")
                    return@executeCancellable FetchResult.Failed(
                        blockedOrRateLimited = true,
                        reason = "HTTP $httpStatus blocked/rate-limited"
                    )
                }
                if (!resp.isSuccessful) {
                    Log.w(GSM_CARD_TAG, "HTTP $httpStatus (unsuccessful) | url=$finalUrl")
                    return@executeCancellable FetchResult.Failed(
                        blockedOrRateLimited = false,
                        reason = "HTTP $httpStatus"
                    )
                }
                val html = resp.body?.string().orEmpty()
                val pageTitle = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)?.groupValues?.getOrNull(1)?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
                Log.i(
                    GSM_CARD_TAG,
                    "HTTP $httpStatus | finalUrl=$finalUrl | bytes=${html.length} | title=\"$pageTitle\""
                )
                if (html.isBlank()) {
                    return@executeCancellable FetchResult.Failed(
                        blockedOrRateLimited = false,
                        reason = "Empty HTML body (HTTP $httpStatus)"
                    )
                }
                if (isBlockedOrTurnstileHtml(html)) {
                    Log.w(
                        GSM_CARD_TAG,
                        "Blocked by GSMArena anti-bot / Cloudflare Turnstile check (title=\"$pageTitle\", HTTP $httpStatus) on $finalUrl"
                    )
                    return@executeCancellable FetchResult.Failed(
                        blockedOrRateLimited = true,
                        reason = "Turnstile check / Cloudflare anti-bot challenge ($pageTitle)"
                    )
                }
                FetchResult.Ok(finalUrl to html)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(GSM_CARD_TAG, "HTTP error on $url: ${t.javaClass.simpleName}: ${t.message}")
            FetchResult.Failed(
                blockedOrRateLimited = false,
                reason = t.message ?: "Network error"
            )
        }
    }

    private suspend fun <T> executeCancellable(
        request: Request,
        handler: (Response) -> T
    ): T = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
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
        battery = battery
    )

    companion object {
        @Volatile
        private var instance: GsmArenaModelCardRepository? = null

        fun getInstance(context: Context): GsmArenaModelCardRepository {
            return instance ?: synchronized(this) {
                instance ?: GsmArenaModelCardRepository(context.applicationContext).also { instance = it }
            }
        }

        private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
        private val NON_DEVICE_HREF_REGEX = Regex(
            """(?i)(news|reviews|makers|search|glossary|compare|contact|privacy|terms|tipus|deals|coverage|network-bands|rumored|piccmp|vidcmp|battery-test)"""
        )
        private val TRAILING_INCHES_PARENS_REGEX = Regex("""\s*\([^)]*\bin\)\s*$""", RegexOption.IGNORE_CASE)
        private val TABLET_REGEX = Regex(
            """(?i)\b(ipad|tablet|matepad|mediapad|surface|pad\s+[a-z0-9]|pad$|tab\s+[a-z0-9]|tab$)\b"""
        )

        fun buildSearchPageUrl(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            return "${GSM_BASE}results.php3?sQuickSearch=yes&sName=$encoded"
        }

        fun normalizeIgnoreCaseAndSpaces(value: String): String =
            BrandNormalization.compactIgnoreSpaces(value)

        fun extractLeadingBrandAndRemainder(
            value: String,
            explicitBrand: String? = null
        ): Pair<String?, String> {
            val id = BrandNormalization.parseIdentity(value, explicitBrand)
            return id.brand to id.strippedCompact
        }

        fun normalizeWithoutBrandPrefix(value: String, explicitBrand: String? = null): String =
            BrandNormalization.parseIdentity(value, explicitBrand).strippedCompact

        fun extractLeadingBrandDisplay(value: String): String =
            BrandNormalization.formatBrandDisplay(BrandNormalization.parseIdentity(value))

        /**
         * Strict exact model matching after ignoring case, spaces, and brand/compound-brand prefixes
         * (e.g. `CMF Phone 2 Pro` == `Nothing CMF Phone 2 Pro`, `Redmi Note 13` == `Xiaomi Redmi Note 13`),
         * while keeping variants (`V80`, `V80 FE`, `V80 Lite`) strictly separate.
         */
        fun isExactModelMatch(
            userQuery: String,
            candidateName: String,
            candidateBrand: String? = null
        ): Boolean {
            val qId = BrandNormalization.parseIdentity(userQuery)
            val cId = BrandNormalization.parseIdentity(candidateName, candidateBrand)
            return BrandNormalization.isExactMatch(qId, cId)
        }

        internal fun isBlockedOrTurnstileHtml(html: String): Boolean {
            val lower = html.lowercase(Locale.ROOT)
            return lower.contains("turnstile check") ||
                lower.contains("challenges.cloudflare.com") ||
                lower.contains("cf-turnstile") ||
                lower.contains("<title>just a moment") ||
                lower.contains("too many requests") ||
                lower.contains("you are being rate limited")
        }

        internal fun extractResultNamesFromSearchDoc(doc: Document): List<String> {
            val anchors = doc.select(".makers li a, .makers a")
            val names = ArrayList<String>(anchors.size)
            for (a in anchors) {
                val labelEl = a.selectFirst("strong span")
                    ?: a.selectFirst("span")
                    ?: a.selectFirst("strong")
                    ?: a
                val normalizedName = Jsoup.parse(labelEl.html().replace(BR_TAG_REGEX, " "))
                    .text()
                    .replace(MULTI_SPACE_REGEX, " ")
                    .trim()
                if (normalizedName.isNotEmpty()) {
                    names.add(normalizedName)
                }
            }
            return names
        }

        internal fun selectExactLinkFromSearchDoc(
            userQuery: String,
            doc: Document
        ): Pair<String, String>? {
            val anchors = doc.select(".makers li a, .makers a")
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

                if (isExactModelMatch(userQuery, normalizedName)) {
                    val fullUrl = normalizeAbsoluteGsmUrl(
                        a.absUrl("href").ifBlank { rawHref }
                    )
                    if (fullUrl.isNotBlank()) {
                        return fullUrl to normalizedName
                    }
                }
            }
            return null
        }

        internal fun parseDevicePageDocument(
            doc: Document,
            deviceUrl: String
        ): ParsedGsmArenaPage? {
            val title = doc.selectFirst("h1.specs-phone-name-title, h1[data-spec=modelname]")
                ?.text()
                ?.replace(MULTI_SPACE_REGEX, " ")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: return null

            val brand = extractLeadingBrandDisplay(title).ifBlank {
                title.substringBefore(' ').takeIf { title.contains(' ') }.orEmpty()
            }
            val deviceType = inferDeviceTypeLabel(title, brand)

            val imgEl = doc.selectFirst(".specs-photo-main img")
                ?: doc.selectFirst(".specs-photo-main a img")
            val rawPhoto = listOfNotNull(
                imgEl?.absUrl("src")?.trim(),
                imgEl?.attr("src")?.trim(),
                imgEl?.absUrl("data-src")?.trim(),
                imgEl?.attr("data-src")?.trim(),
                imgEl?.absUrl("data-lazy-src")?.trim(),
                imgEl?.attr("data-lazy-src")?.trim()
            ).firstOrNull { it.isNotBlank() && !it.startsWith("data:", ignoreCase = true) }.orEmpty()
            val photoUrl = normalizeAbsoluteGsmUrl(rawPhoto).takeIf { it.isNotBlank() }

            val rawScreenSize = cleanSpecText(doc.selectFirst("[data-spec=displaysize]")?.text())
            val screenSize = formatConciseScreenSize(rawScreenSize)

            val rawDimensions = cleanSpecText(doc.selectFirst("[data-spec=dimensions]")?.text())
            val dimensions = formatConciseDimensions(rawDimensions)

            val resolution = cleanSpecText(doc.selectFirst("[data-spec=displayresolution]")?.text())
            val displayType = cleanSpecText(doc.selectFirst("[data-spec=displaytype]")?.text())
            val launchDate = extractLaunchDate(
                statusText = cleanSpecText(doc.selectFirst("[data-spec=status]")?.text()),
                releasedHlText = cleanSpecText(doc.selectFirst("[data-spec=released-hl]")?.text()),
                announcedText = cleanSpecText(doc.selectFirst("[data-spec=year]")?.text())
            )
            val chipset = cleanSpecText(doc.selectFirst("[data-spec=chipset]")?.text())
            val memory = cleanSpecText(doc.selectFirst("[data-spec=internalmemory]")?.text())
            val battery = cleanSpecText(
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
                battery = battery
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

        private fun cleanSpecText(raw: String?): String? {
            val cleaned = raw?.replace(MULTI_SPACE_REGEX, " ")?.trim().orEmpty()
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
