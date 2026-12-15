package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val BEST_DEALS_TAG = "BestDealsRepo"

@Immutable
data class BestDealPhone(
    val modelName: String,
    val priceDisplay: String,
    val discountPercent: Int,
    val storeName: String,
    val imageUrl: String = "",
    val beebomDealUrl: String = ""
)

@Immutable
data class BestDealsSnapshot(
    val deals: List<BestDealPhone> = emptyList(),
    val fetchedAtMs: Long = 0L
)

sealed class BestDealsFetchResult {
    data class Success(val snapshot: BestDealsSnapshot) : BestDealsFetchResult()
    data class Blocked(val httpStatus: Int, val reason: String) : BestDealsFetchResult()
    data class StructureChanged(val reason: String) : BestDealsFetchResult()
    data class Failed(val reason: String) : BestDealsFetchResult()
}

/**
 * Fetches and caches the top 10 best mobile deals sorted by discount % from Beebom
 * (`https://gadgets.beebom.com/mobile-deals`) using OkHttp + Jsoup.
 *
 * Rules enforced:
 * - Zero API keys, tokens, AI, or hardcoded/invented deals.
 * - Uses ONLY the main deals list (`astro-island[props*=initialDeals]` / main deals DOM),
 *   strictly excluding "Missed Deals" / "Missed Smartphone Deals" and "Popular Phones".
 * - One entry per model (strips RAM/storage variant suffixes and keeps the highest discount %).
 * - Sorts by discount % descending, keeps top 10.
 * - Never bypasses blocks/captchas; keeps saved list and notifies user on block or layout change.
 * - Pre-caches deal photos via Coil disk + memory cache.
 */
class BestDealsRepository internal constructor(
    context: Context,
    private val prefsName: String = PREFS_NAME,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val htmlFetcher: (() -> HtmlFetchOutcome)? = null
) {

    internal sealed class HtmlFetchOutcome {
        data class Ok(val httpStatus: Int, val html: String) : HtmlFetchOutcome()
        data class Blocked(val httpStatus: Int, val reason: String) : HtmlFetchOutcome()
        data class Error(val reason: String) : HtmlFetchOutcome()
    }

    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    }
    private val refreshMutex = Mutex()

    private val _snapshot = MutableStateFlow(loadSavedSnapshot())
    val snapshot: StateFlow<BestDealsSnapshot> = _snapshot.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _statusWarning = MutableStateFlow<String?>(null)
    val statusWarning: StateFlow<String?> = _statusWarning.asStateFlow()

    fun hasSavedDeals(): Boolean = _snapshot.value.deals.isNotEmpty()

    fun clearStatusWarning() {
        _statusWarning.value = null
    }

    /**
     * Refreshes Best Deals if no deals are saved or if [maxAgeMs] has elapsed since last fetch.
     * Replaces saved data ONLY after a valid, non-empty parse.
     */
    suspend fun refreshIfStale(
        force: Boolean = false,
        maxAgeMs: Long = SIX_HOURS_MS
    ): BestDealsFetchResult = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val current = _snapshot.value
            val now = clock()
            if (!force && current.deals.isNotEmpty() && current.fetchedAtMs > 0L && (now - current.fetchedAtMs) < maxAgeMs) {
                precacheDealImages(current.deals)
                return@withLock BestDealsFetchResult.Success(current)
            }

            _isRefreshing.value = true
            try {
                val fetchOutcome = try {
                    if (htmlFetcher != null) {
                        htmlFetcher.invoke()
                    } else {
                        fetchLiveHtml(appContext)
                    }
                } catch (t: Throwable) {
                    HtmlFetchOutcome.Error(t.message ?: "Network error")
                }

                when (fetchOutcome) {
                    is HtmlFetchOutcome.Blocked -> {
                        val warningMsg = "Beebom blocked Best Deals (HTTP ${fetchOutcome.httpStatus}). Keeping saved deals."
                        safeLogW("Beebom blocked Best Deals (NOT bypassed): HTTP ${fetchOutcome.httpStatus} - ${fetchOutcome.reason}")
                        _statusWarning.value = warningMsg
                        BestDealsFetchResult.Blocked(fetchOutcome.httpStatus, fetchOutcome.reason)
                    }
                    is HtmlFetchOutcome.Error -> {
                        safeLogW("Best deals fetch failed (keeping saved deals): ${fetchOutcome.reason}")
                        BestDealsFetchResult.Failed(fetchOutcome.reason)
                    }
                    is HtmlFetchOutcome.Ok -> {
                        when (val parsed = parseBestDealsFromHtml(fetchOutcome.html)) {
                            is ParseOutcome.Success -> {
                                val updated = BestDealsSnapshot(
                                    deals = parsed.deals.take(MAX_BEST_DEALS),
                                    fetchedAtMs = now
                                )
                                saveSnapshot(updated)
                                _snapshot.value = updated
                                _statusWarning.value = null
                                precacheDealImages(updated.deals)
                                safeLogI("Saved ${updated.deals.size} Beebom best deals: ${updated.deals.joinToString { "${it.modelName} (${it.discountPercent}% off, ${it.priceDisplay}, ${it.storeName})" }}")
                                BestDealsFetchResult.Success(updated)
                            }
                            is ParseOutcome.StructureChanged -> {
                                val warningMsg = "Beebom Best Deals page layout changed. Keeping saved deals."
                                safeLogW("Beebom deals structure changed: ${parsed.reason}")
                                _statusWarning.value = warningMsg
                                BestDealsFetchResult.StructureChanged(parsed.reason)
                            }
                            is ParseOutcome.Empty -> {
                                safeLogW("Best deals parse returned empty list (keeping saved deals): ${parsed.reason}")
                                BestDealsFetchResult.Failed(parsed.reason)
                            }
                        }
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun precacheDealImages(deals: List<BestDealPhone>) {
        if (deals.isEmpty()) return
        try {
            val loader = appContext.imageLoader
            for (deal in deals) {
                val url = deal.imageUrl.trim()
                if (!url.startsWith("https://", ignoreCase = true)) continue
                val req = ImageRequest.Builder(appContext)
                    .data(url)
                    .addHeader("User-Agent", MOBILE_USER_AGENT)
                    .size(160, 160)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .build()
                loader.enqueue(req)
            }
        } catch (_: Throwable) {
        }
    }

    private fun saveSnapshot(snapshot: BestDealsSnapshot) {
        if (snapshot.deals.isEmpty()) return
        try {
            val arr = JSONArray()
            for (deal in snapshot.deals.take(MAX_BEST_DEALS)) {
                arr.put(
                    JSONObject().apply {
                        put("modelName", deal.modelName)
                        put("priceDisplay", deal.priceDisplay)
                        put("discountPercent", deal.discountPercent)
                        put("storeName", deal.storeName)
                        put("imageUrl", deal.imageUrl)
                        put("beebomDealUrl", deal.beebomDealUrl)
                    }
                )
            }
            val root = JSONObject().apply {
                put("fetchedAtMs", snapshot.fetchedAtMs)
                put("deals", arr)
            }
            prefs.edit().putString(KEY_SNAPSHOT_JSON, root.toString()).apply()
        } catch (t: Throwable) {
            safeLogW("Failed saving best deals snapshot: ${t.message}")
        }
    }

    private fun loadSavedSnapshot(): BestDealsSnapshot {
        return try {
            val raw = prefs.getString(KEY_SNAPSHOT_JSON, null) ?: return BestDealsSnapshot()
            val root = JSONObject(raw)
            val fetchedAtMs = root.optLong("fetchedAtMs", 0L)
            val arr = root.optJSONArray("deals") ?: return BestDealsSnapshot()
            val deals = ArrayList<BestDealPhone>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("modelName", "").trim()
                val price = obj.optString("priceDisplay", "").trim()
                val discount = obj.optInt("discountPercent", 0)
                val store = obj.optString("storeName", "").trim()
                val imgUrl = normalizeBeebomImageUrl(obj.optString("imageUrl", ""))
                val dealUrl = obj.optString("beebomDealUrl", "").trim()
                if (name.isNotEmpty() && price.isNotEmpty() && discount > 0) {
                    deals.add(
                        BestDealPhone(
                            modelName = name,
                            priceDisplay = price,
                            discountPercent = discount,
                            storeName = store,
                            imageUrl = imgUrl,
                            beebomDealUrl = dealUrl
                        )
                    )
                }
            }
            BestDealsSnapshot(
                deals = deals.take(MAX_BEST_DEALS),
                fetchedAtMs = fetchedAtMs
            )
        } catch (_: Throwable) {
            BestDealsSnapshot()
        }
    }

    private fun safeLogI(msg: String) {
        try {
            Log.i(BEST_DEALS_TAG, msg)
        } catch (_: Throwable) {
        }
    }

    private fun safeLogW(msg: String) {
        try {
            Log.w(BEST_DEALS_TAG, msg)
        } catch (_: Throwable) {
        }
    }

    internal sealed class ParseOutcome {
        data class Success(val deals: List<BestDealPhone>) : ParseOutcome()
        data class StructureChanged(val reason: String) : ParseOutcome()
        data class Empty(val reason: String) : ParseOutcome()
    }

    companion object {
        const val SOURCE_URL = "https://gadgets.beebom.com/mobile-deals"
        const val MAX_BEST_DEALS = 10
        const val HOME_PREVIEW_DEALS = 4
        const val SIX_HOURS_MS = 6L * 60L * 60L * 1000L
        const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
        private const val PREFS_NAME = "glass_finder_best_deals_v1"
        private const val KEY_SNAPSHOT_JSON = "best_deals_snapshot"

        const val MOBILE_USER_AGENT = LatestLaunchesRepository.MOBILE_USER_AGENT

        private val TABLET_TITLE_REGEX = Regex(
            """(?i)\b(?:tab|tablet|ipad|pad)\b"""
        )
        private val UPCOMING_OR_RUMOURED_REGEX = Regex(
            """(?i)\b(?:upcoming|rumou?red|expected|not\s+released|not\s+launched|unreleased|unofficial|coming\s+soon|discontinued)\b"""
        )
        private val BLOCKED_HTML_REGEX = Regex(
            """(?i)(?:just a moment\.\.\.|cf-browser-verification|challenges\.cloudflare\.com|access denied|attention required!|verify you are human|captcha|enable javascript and cookies)"""
        )
        private val DISCOUNT_NUMBER_REGEX = Regex("""(\d{1,2})\s*%""")
        private val PRICE_TEXT_REGEX = Regex("""₹\s*[0-9,]+""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        @Volatile
        private var instance: BestDealsRepository? = null

        fun getInstance(context: Context): BestDealsRepository {
            return instance ?: synchronized(this) {
                instance ?: BestDealsRepository(context.applicationContext).also { instance = it }
            }
        }

        internal fun createForTesting(
            context: Context,
            prefsName: String,
            clock: () -> Long,
            htmlFetcher: () -> HtmlFetchOutcome
        ): BestDealsRepository {
            return BestDealsRepository(
                context = context,
                prefsName = prefsName,
                clock = clock,
                htmlFetcher = htmlFetcher
            )
        }

        fun formatPricesAsOf(fetchedAtMs: Long): String {
            if (fetchedAtMs <= 0L) return ""
            val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH)
            return "Prices as of ${fmt.format(Date(fetchedAtMs))}"
        }

        fun formatPriceAsOf(fetchedAtMs: Long): String {
            if (fetchedAtMs <= 0L) return ""
            val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH)
            return "Price as of ${fmt.format(Date(fetchedAtMs))}"
        }

        internal fun fetchLiveHtml(context: Context?): HtmlFetchOutcome {
            val client = if (context != null) {
                NetworkHelper.sharedClient(context).newBuilder()
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .build()
            } else {
                OkHttpClient.Builder()
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .build()
            }

            val req = Request.Builder()
                .url(SOURCE_URL)
                .header("User-Agent", MOBILE_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-IN,en-US;q=0.9,en;q=0.8")
                .build()

            return try {
                // Retry transient IO/5xx errors, but DO NOT retry or bypass 401/403/429 blocks
                var blockedOutcome: HtmlFetchOutcome.Blocked? = null
                val result = NetworkHelper.executeWithRetry(
                    client = client,
                    request = req
                ) { resp ->
                    val status = resp.code
                    val html = resp.body?.string().orEmpty()
                    if (status == 401 || status == 403 || status == 429) {
                        blockedOutcome = HtmlFetchOutcome.Blocked(status, "HTTP $status from Beebom")
                        return@executeWithRetry blockedOutcome!!
                    }
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP $status from Beebom")
                    }
                    if (isBlockedHtml(html)) {
                        blockedOutcome = HtmlFetchOutcome.Blocked(status, "Anti-bot / challenge page detected")
                        return@executeWithRetry blockedOutcome!!
                    }
                    if (html.isBlank()) {
                        throw IOException("Empty HTML body from Beebom")
                    }
                    HtmlFetchOutcome.Ok(status, html)
                }
                blockedOutcome ?: result
            } catch (t: Throwable) {
                HtmlFetchOutcome.Error(t.message ?: "Network error")
            }
        }

        internal fun isBlockedHtml(html: String): Boolean {
            if (html.isBlank()) return false
            if (html.contains("initialDeals") || html.contains("mobile-deals")) return false
            val head = html.take(5000)
            return BLOCKED_HTML_REGEX.containsMatchIn(head)
        }

        private fun normalizeBeebomImageUrl(rawUrl: String): String {
            val cleaned = rawUrl.trim().replace(" ", "%20")
            if (cleaned.isBlank() || cleaned.startsWith("data:", ignoreCase = true)) return ""
            if (cleaned.contains("/stores/", ignoreCase = true)) return ""
            return when {
                cleaned.startsWith("https://", ignoreCase = true) -> cleaned
                cleaned.startsWith("http://", ignoreCase = true) -> "https://" + cleaned.substring(7)
                cleaned.startsWith("//") -> "https:$cleaned"
                cleaned.startsWith("/") -> "https://gadgets.beebom.com$cleaned"
                else -> ""
            }
        }

        private fun buildBeebomDealPageUrl(rawSlug: String): String {
            val cleaned = rawSlug.trim()
            if (cleaned.isBlank()) return SOURCE_URL
            return when {
                cleaned.startsWith("https://", ignoreCase = true) -> cleaned
                cleaned.startsWith("http://", ignoreCase = true) -> "https://" + cleaned.substring(7)
                cleaned.startsWith("/mobile/", ignoreCase = true) -> "https://gadgets.beebom.com$cleaned"
                cleaned.startsWith("/") -> "https://gadgets.beebom.com$cleaned"
                else -> "https://gadgets.beebom.com/mobile/$cleaned"
            }
        }

        private fun cleanStoreDisplayName(rawStore: String, rawLink: String): String {
            val s = rawStore.replace(MULTI_SPACE_REGEX, " ").trim()
            if (s.isNotBlank()) {
                return when {
                    s.contains("amazon", ignoreCase = true) -> "Amazon"
                    s.contains("flipkart", ignoreCase = true) -> "Flipkart"
                    s.contains("croma", ignoreCase = true) -> "Croma"
                    s.contains("reliance", ignoreCase = true) -> "Reliance Digital"
                    s.contains("vijay", ignoreCase = true) -> "Vijay Sales"
                    s.contains("tata", ignoreCase = true) -> "Tata CLiQ"
                    else -> s.replace('-', ' ').split(' ').joinToString(" ") { w ->
                        w.replaceFirstChar { c -> c.titlecase(Locale.ENGLISH) }
                    }
                }
            }
            val url = rawLink.lowercase(Locale.ROOT)
            return when {
                "amazon." in url -> "Amazon"
                "flipkart." in url -> "Flipkart"
                "croma." in url -> "Croma"
                "reliancedigital." in url -> "Reliance Digital"
                "vijaysales." in url -> "Vijay Sales"
                else -> "Store"
            }
        }

        private fun canonicalDealModelKey(cleanModelName: String): String {
            val baseKey = LatestLaunchesRepository.canonicalModelKey(cleanModelName)
            return when {
                baseKey.startsWith("moto") && !baseKey.startsWith("motorola") ->
                    "motorola" + baseKey.removePrefix("moto")
                else -> baseKey
            }
        }

        private data class RawDealEntry(
            val name: String,
            val slug: String,
            val skuType: String,
            val priceDisplay: String,
            val discountPercent: Int,
            val storeName: String,
            val imageUrl: String,
            val index: Int
        )

        private fun astroVal(obj: JSONObject, key: String): Any? {
            val v = obj.opt(key) ?: return null
            if (v === JSONObject.NULL) return null
            return if (v is JSONArray && v.length() >= 2 && v.optInt(0, -1) in 0..2) {
                val inner = v.opt(1)
                if (inner === JSONObject.NULL) null else inner
            } else {
                v
            }
        }

        private fun astroStr(obj: JSONObject, key: String): String {
            val raw = astroVal(obj, key) ?: return ""
            return raw.toString().trim()
        }

        private fun astroInt(obj: JSONObject, key: String): Int {
            val raw = astroVal(obj, key) ?: return 0
            return when (raw) {
                is Number -> raw.toInt()
                is String -> raw.trim().toDoubleOrNull()?.toInt() ?: 0
                else -> 0
            }
        }

        private fun astroImageUrl(obj: JSONObject): String {
            val imgObj = astroVal(obj, "image") as? JSONObject
            val fromImage = imgObj?.let { astroStr(it, "url") }.orEmpty()
            if (fromImage.isNotBlank()) return normalizeBeebomImageUrl(fromImage)

            val titleImgObj = astroVal(obj, "titleImage") as? JSONObject
            val fromTitleImg = titleImgObj?.let { astroStr(it, "url") }.orEmpty()
            if (fromTitleImg.isNotBlank()) return normalizeBeebomImageUrl(fromTitleImg)

            val imagesList = astroVal(obj, "images") as? JSONArray
            if (imagesList != null) {
                for (i in 0 until imagesList.length()) {
                    val elem = imagesList.opt(i)
                    val entryObj = when {
                        elem is JSONArray && elem.length() >= 2 -> elem.optJSONObject(1)
                        elem is JSONObject -> elem
                        else -> null
                    }
                    val url = entryObj?.let { astroStr(it, "url") }.orEmpty()
                    val norm = normalizeBeebomImageUrl(url)
                    if (norm.isNotBlank()) return norm
                }
            }
            return ""
        }

        private fun extractMainDealsFromAstroIslands(doc: org.jsoup.nodes.Document): List<RawDealEntry> {
            val islands = doc.select("astro-island[props*=initialDeals]")
            if (islands.isEmpty()) return emptyList()
            val out = ArrayList<RawDealEntry>()
            for (island in islands) {
                val propsRaw = island.attr("props").trim()
                if (propsRaw.isBlank()) continue
                val propsObj = try {
                    JSONObject(propsRaw)
                } catch (_: Throwable) {
                    continue
                }
                val initialDealsObj = astroVal(propsObj, "initialDeals") as? JSONObject ?: continue
                val mobilesArr = astroVal(initialDealsObj, "mobiles") as? JSONArray ?: continue
                for (k in 0 until mobilesArr.length()) {
                    val rawElem = mobilesArr.opt(k)
                    val itemObj = when {
                        rawElem is JSONArray && rawElem.length() >= 2 -> rawElem.optJSONObject(1)
                        rawElem is JSONObject -> rawElem
                        else -> null
                    } ?: continue

                    val name = astroStr(itemObj, "name")
                    val price = astroStr(itemObj, "price").ifBlank {
                        val rawPrice = astroVal(itemObj, "price")
                        if (rawPrice is Number) "₹${rawPrice.toInt()}" else ""
                    }
                    val discount = astroInt(itemObj, "pricePercentDropFromEMA")
                    if (name.isBlank() || price.isBlank() || discount <= 0) continue

                    val gtsObj = astroVal(itemObj, "primaryGTS") as? JSONObject
                    val rawStore = gtsObj?.let { astroStr(it, "displayName").ifBlank { astroStr(it, "name") } }.orEmpty()
                    val rawGtsLink = gtsObj?.let { astroStr(it, "link") }.orEmpty()

                    out.add(
                        RawDealEntry(
                            name = name,
                            slug = astroStr(itemObj, "slug"),
                            skuType = astroStr(itemObj, "skuType"),
                            priceDisplay = price,
                            discountPercent = discount,
                            storeName = cleanStoreDisplayName(rawStore, rawGtsLink),
                            imageUrl = astroImageUrl(itemObj),
                            index = out.size
                        )
                    )
                }
            }
            return out
        }

        private fun isExcludedDealSectionText(text: String): Boolean {
            return text.contains("missed deal", ignoreCase = true) ||
                text.contains("missed smartphone deal", ignoreCase = true) ||
                text.contains("popular phone", ignoreCase = true) ||
                text.contains("latest news", ignoreCase = true)
        }

        private fun isInsideExcludedContainer(el: Element): Boolean {
            var cur: Element? = el
            while (cur != null) {
                val tag = cur.tagName().lowercase(Locale.ROOT)
                if (tag == "body" || tag == "html" || tag == "#root") break
                val idAndClass = "${cur.id()} ${cur.className()}"
                if (idAndClass.contains("missed", ignoreCase = true) ||
                    idAndClass.contains("popular", ignoreCase = true) ||
                    idAndClass.contains("carousel", ignoreCase = true)
                ) {
                    return true
                }
                for (child in cur.children()) {
                    val childTag = child.tagName().lowercase(Locale.ROOT)
                    if (childTag == "h1" || childTag == "h2" || childTag == "h3" || childTag == "header") {
                        if (isExcludedDealSectionText(child.text())) return true
                    } else if (childTag == "div" && child.select("div[class*=_card_]").isEmpty()) {
                        val headerText = child.select("h1, h2, h3").text()
                        if (headerText.isNotBlank() && isExcludedDealSectionText(headerText)) return true
                    }
                }
                cur = cur.parent()
            }
            return false
        }

        private fun extractDomMainDealsFallback(doc: org.jsoup.nodes.Document): List<RawDealEntry> {
            val cards = doc.select("div[class*=_card_]")
            if (cards.isEmpty()) return emptyList()
            val out = ArrayList<RawDealEntry>()
            for (card in cards) {
                if (isInsideExcludedContainer(card)) continue
                val linkEl = card.selectFirst("a[href*=/mobile/], a[href*=/tablet/]") ?: continue
                val href = linkEl.attr("href").trim()
                val title = card.selectFirst("h2, h3, [class*=title], a[href*=/mobile/]")
                    ?.text()
                    ?.replace(MULTI_SPACE_REGEX, " ")
                    ?.trim()
                    .orEmpty()
                if (title.isBlank()) continue

                val cardText = card.text()
                val discount = DISCOUNT_NUMBER_REGEX.find(cardText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val price = PRICE_TEXT_REGEX.find(cardText)?.value?.replace(" ", "").orEmpty()
                if (discount <= 0 || price.isBlank()) continue

                val storeAlt = card.select("img[src*=/stores/], img[alt*=Amazon], img[alt*=Flipkart]")
                    .firstOrNull()
                    ?.let { img -> img.attr("alt").ifBlank { img.attr("src") } }
                    .orEmpty()
                val gtsHref = card.selectFirst("a[href*=amazon.], a[href*=flipkart.], a[href*=croma.]")
                    ?.attr("href")
                    .orEmpty()
                val productImg = card.select("img")
                    .firstOrNull { !it.attr("src").contains("/stores/", ignoreCase = true) }
                    ?.let { img -> normalizeBeebomImageUrl(img.absUrl("src").ifBlank { img.attr("src") }) }
                    .orEmpty()

                out.add(
                    RawDealEntry(
                        name = title,
                        slug = href,
                        skuType = if (href.contains("/tablet", ignoreCase = true)) "tablet" else "mobile",
                        priceDisplay = price,
                        discountPercent = discount,
                        storeName = cleanStoreDisplayName(storeAlt, gtsHref),
                        imageUrl = productImg,
                        index = out.size
                    )
                )
            }
            return out
        }

        internal fun parseBestDealsFromHtml(html: String): ParseOutcome {
            val doc = Jsoup.parse(html, SOURCE_URL)
            val astroDeals = extractMainDealsFromAstroIslands(doc)
            val rawDeals = astroDeals.ifEmpty { extractDomMainDealsFallback(doc) }

            if (rawDeals.isEmpty()) {
                return ParseOutcome.StructureChanged(
                    "No main deals found on Beebom (checked astro-island[props*=initialDeals] and main deal cards)"
                )
            }

            data class Candidate(
                val cleanName: String,
                val hadVariantSuffix: Boolean,
                val priceDisplay: String,
                val discountPercent: Int,
                val storeName: String,
                val imageUrl: String,
                val beebomDealUrl: String,
                val originalIndex: Int
            )

            val byModelKey = LinkedHashMap<String, Candidate>()
            for (entry in rawDeals) {
                val rawTitle = entry.name.trim()
                if (rawTitle.isBlank()) continue
                if (entry.skuType.equals("tablet", ignoreCase = true) ||
                    entry.slug.contains("/tablet", ignoreCase = true) ||
                    TABLET_TITLE_REGEX.containsMatchIn(rawTitle)
                ) {
                    continue
                }
                if (UPCOMING_OR_RUMOURED_REGEX.containsMatchIn(rawTitle)) continue
                if (entry.discountPercent <= 0 || entry.priceDisplay.isBlank()) continue

                val cleanName = LatestLaunchesRepository.stripVariantSuffixes(rawTitle)
                if (cleanName.length < 2) continue
                val hadVariantSuffix = !cleanName.equals(rawTitle, ignoreCase = true)
                val modelKey = canonicalDealModelKey(cleanName)
                if (modelKey.isEmpty()) continue

                val candidate = Candidate(
                    cleanName = cleanName,
                    hadVariantSuffix = hadVariantSuffix,
                    priceDisplay = entry.priceDisplay,
                    discountPercent = entry.discountPercent,
                    storeName = entry.storeName,
                    imageUrl = entry.imageUrl,
                    beebomDealUrl = buildBeebomDealPageUrl(entry.slug),
                    originalIndex = entry.index
                )

                val existing = byModelKey[modelKey]
                if (existing == null) {
                    byModelKey[modelKey] = candidate
                } else {
                    val preferNew = candidate.discountPercent > existing.discountPercent
                    val base = if (preferNew) candidate else existing
                    val other = if (preferNew) existing else candidate
                    val bestDisplayName = when {
                        !existing.hadVariantSuffix -> existing.cleanName
                        !candidate.hadVariantSuffix -> candidate.cleanName
                        else -> base.cleanName
                    }
                    byModelKey[modelKey] = base.copy(
                        cleanName = bestDisplayName,
                        hadVariantSuffix = existing.hadVariantSuffix && candidate.hadVariantSuffix,
                        imageUrl = base.imageUrl.ifBlank { other.imageUrl },
                        storeName = base.storeName.ifBlank { other.storeName },
                        beebomDealUrl = base.beebomDealUrl.ifBlank { other.beebomDealUrl },
                        originalIndex = minOf(existing.originalIndex, candidate.originalIndex)
                    )
                }
            }

            val sortedTop10 = byModelKey.values
                .sortedWith(
                    compareByDescending<Candidate> { it.discountPercent }
                        .thenBy { it.originalIndex }
                )
                .take(MAX_BEST_DEALS)
                .map {
                    BestDealPhone(
                        modelName = it.cleanName,
                        priceDisplay = it.priceDisplay,
                        discountPercent = it.discountPercent,
                        storeName = it.storeName,
                        imageUrl = it.imageUrl,
                        beebomDealUrl = it.beebomDealUrl
                    )
                }

            return if (sortedTop10.isEmpty()) {
                ParseOutcome.Empty("No valid smartphone deals remained after filtering tablets and variants")
            } else {
                ParseOutcome.Success(sortedTop10)
            }
        }
    }
}
