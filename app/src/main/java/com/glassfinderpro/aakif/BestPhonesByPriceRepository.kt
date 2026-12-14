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
import kotlinx.coroutines.flow.update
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
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val BEST_PRICE_TAG = "BestPhonesByPriceRepo"

enum class PriceBracketOption(
    val maxPriceInr: Int,
    val chipLabel: String,
    val fullTitle: String,
    val pageUrl: String
) {
    UNDER_10K(10_000, "Under ₹10K", "Under ₹10,000", "https://gadgets.beebom.com/best-phones-under-10000"),
    UNDER_15K(15_000, "15K", "Under ₹15,000", "https://gadgets.beebom.com/best-phones-under-15000"),
    UNDER_20K(20_000, "20K", "Under ₹20,000", "https://gadgets.beebom.com/best-phones-under-20000"),
    UNDER_25K(25_000, "25K", "Under ₹25,000", "https://gadgets.beebom.com/best-phones-under-25000"),
    UNDER_30K(30_000, "30K", "Under ₹30,000", "https://gadgets.beebom.com/best-phones-under-30000"),
    UNDER_40K(40_000, "40K", "Under ₹40,000", "https://gadgets.beebom.com/best-phones-under-40000"),
    UNDER_50K(50_000, "50K", "Under ₹50,000", "https://gadgets.beebom.com/best-phones-under-50000"),
    UNDER_60K(60_000, "60K", "Under ₹60,000", "https://gadgets.beebom.com/best-phones-under-60000");

    companion object {
        val DEFAULT: PriceBracketOption = UNDER_15K
    }
}

@Immutable
data class BestPricePhone(
    val modelName: String,
    val priceDisplay: String,
    val priceInr: Int,
    val storeName: String = "",
    val imageUrl: String = "",
    val beebomUrl: String = ""
) {
    fun toDealPhone(): BestDealPhone {
        return BestDealPhone(
            modelName = modelName,
            priceDisplay = priceDisplay,
            discountPercent = 0,
            storeName = storeName,
            imageUrl = imageUrl,
            beebomDealUrl = beebomUrl
        )
    }
}

@Immutable
data class BestPhonesByPriceSnapshot(
    val bracket: PriceBracketOption,
    val phones: List<BestPricePhone> = emptyList(),
    val fetchedAtMs: Long = 0L
)

sealed class BestPhonesByPriceFetchResult {
    data class Success(val snapshot: BestPhonesByPriceSnapshot) : BestPhonesByPriceFetchResult()
    data class SkippedFresh(val snapshot: BestPhonesByPriceSnapshot) : BestPhonesByPriceFetchResult()
    data class Blocked(val httpStatus: Int, val reason: String) : BestPhonesByPriceFetchResult()
    data class StructureChanged(val reason: String) : BestPhonesByPriceFetchResult()
    data class Failed(val reason: String) : BestPhonesByPriceFetchResult()
}

/**
 * Fetches, filters, caches, and serves Beebom's "Best Phones by Price" lists
 * (lazy per-chip loading with 12-hour per-bracket persistence, never prefetching
 * unselected brackets and never bypassing anti-bot blocks).
 */
class BestPhonesByPriceRepository internal constructor(
    context: Context,
    private val prefsName: String = PREFS_NAME,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val htmlFetcher: ((String) -> HtmlFetchOutcome)? = null
) {

    internal sealed class HtmlFetchOutcome {
        data class Ok(val httpStatus: Int, val html: String) : HtmlFetchOutcome()
        data class Blocked(val httpStatus: Int, val reason: String) : HtmlFetchOutcome()
        data class Error(val reason: String) : HtmlFetchOutcome()
    }

    internal sealed class ParseOutcome {
        data class Success(val phones: List<BestPricePhone>) : ParseOutcome()
        data class StructureChanged(val reason: String) : ParseOutcome()
    }

    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    }
    private val fetchLocks = ConcurrentHashMap<PriceBracketOption, Mutex>()

    private val _selectedBracket = MutableStateFlow(PriceBracketOption.DEFAULT)
    val selectedBracket: StateFlow<PriceBracketOption> = _selectedBracket.asStateFlow()

    private val _snapshots = MutableStateFlow(loadAllPersistedSnapshots())
    val snapshots: StateFlow<Map<PriceBracketOption, BestPhonesByPriceSnapshot>> = _snapshots.asStateFlow()

    private val _loadingBrackets = MutableStateFlow<Set<PriceBracketOption>>(emptySet())
    val loadingBrackets: StateFlow<Set<PriceBracketOption>> = _loadingBrackets.asStateFlow()

    private val _statusWarning = MutableStateFlow<String?>(null)
    val statusWarning: StateFlow<String?> = _statusWarning.asStateFlow()

    fun selectBracket(bracket: PriceBracketOption) {
        _selectedBracket.value = bracket
    }

    fun clearStatusWarning() {
        _statusWarning.value = null
    }

    suspend fun loadBracketIfStale(
        bracket: PriceBracketOption,
        force: Boolean = false,
        maxAgeMs: Long = TWELVE_HOURS_MS
    ): BestPhonesByPriceFetchResult = withContext(Dispatchers.IO) {
        val lock = fetchLocks.getOrPut(bracket) { Mutex() }
        lock.withLock {
            val now = clock()
            val current = _snapshots.value[bracket]
                ?: BestPhonesByPriceSnapshot(bracket = bracket)
            val isFresh = !force &&
                current.phones.isNotEmpty() &&
                current.fetchedAtMs > 0L &&
                (now - current.fetchedAtMs) < maxAgeMs
            if (isFresh) {
                return@withLock BestPhonesByPriceFetchResult.SkippedFresh(current)
            }

            _loadingBrackets.update { it + bracket }
            try {
                val outcome = try {
                    if (htmlFetcher != null) {
                        htmlFetcher.invoke(bracket.pageUrl)
                    } else {
                        fetchLiveHtml(appContext, bracket.pageUrl)
                    }
                } catch (t: Throwable) {
                    HtmlFetchOutcome.Error(t.message ?: "Network error")
                }

                when (outcome) {
                    is HtmlFetchOutcome.Blocked -> {
                        safeLogW("Beebom blocked ${bracket.fullTitle} (NOT bypassed): ${outcome.reason}")
                        _statusWarning.value =
                            "Beebom blocked phones ${bracket.fullTitle.lowercase(Locale.ROOT)} (HTTP ${outcome.httpStatus}). Keeping saved list."
                        BestPhonesByPriceFetchResult.Blocked(outcome.httpStatus, outcome.reason)
                    }
                    is HtmlFetchOutcome.Error -> {
                        safeLogW("Beebom ${bracket.fullTitle} fetch failed: ${outcome.reason}")
                        BestPhonesByPriceFetchResult.Failed(outcome.reason)
                    }
                    is HtmlFetchOutcome.Ok -> {
                        when (val parsed = parsePhonesFromHtml(outcome.html, bracket.maxPriceInr)) {
                            is ParseOutcome.StructureChanged -> {
                                safeLogW("Beebom ${bracket.fullTitle} structure changed: ${parsed.reason}")
                                _statusWarning.value =
                                    "Beebom changed its ${bracket.fullTitle.lowercase(Locale.ROOT)} page format. Keeping saved list."
                                BestPhonesByPriceFetchResult.StructureChanged(parsed.reason)
                            }
                            is ParseOutcome.Success -> {
                                val updated = BestPhonesByPriceSnapshot(
                                    bracket = bracket,
                                    phones = parsed.phones,
                                    fetchedAtMs = clock()
                                )
                                persistSnapshot(updated)
                                _snapshots.update { it + (bracket to updated) }
                                _statusWarning.value = null
                                precacheImages(parsed.phones)
                                BestPhonesByPriceFetchResult.Success(updated)
                            }
                        }
                    }
                }
            } finally {
                _loadingBrackets.update { it - bracket }
            }
        }
    }

    private fun loadAllPersistedSnapshots(): Map<PriceBracketOption, BestPhonesByPriceSnapshot> {
        val out = LinkedHashMap<PriceBracketOption, BestPhonesByPriceSnapshot>()
        for (bracket in PriceBracketOption.entries) {
            val raw = prefs.getString(prefKeyFor(bracket), null) ?: continue
            val parsed = deserializeSnapshot(bracket, raw)
            if (parsed != null && parsed.phones.isNotEmpty()) {
                out[bracket] = parsed
            }
        }
        return out
    }

    private fun persistSnapshot(snapshot: BestPhonesByPriceSnapshot) {
        val root = JSONObject().apply {
            put("fetchedAtMs", snapshot.fetchedAtMs)
            val arr = JSONArray()
            for (phone in snapshot.phones) {
                arr.put(
                    JSONObject().apply {
                        put("modelName", phone.modelName)
                        put("priceDisplay", phone.priceDisplay)
                        put("priceInr", phone.priceInr)
                        put("storeName", phone.storeName)
                        put("imageUrl", phone.imageUrl)
                        put("beebomUrl", phone.beebomUrl)
                    }
                )
            }
            put("phones", arr)
        }
        prefs.edit().putString(prefKeyFor(snapshot.bracket), root.toString()).apply()
    }

    private fun deserializeSnapshot(
        bracket: PriceBracketOption,
        raw: String
    ): BestPhonesByPriceSnapshot? {
        return try {
            val root = JSONObject(raw)
            val fetchedAt = root.optLong("fetchedAtMs", 0L)
            val arr = root.optJSONArray("phones") ?: JSONArray()
            val list = ArrayList<BestPricePhone>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("modelName").trim()
                val priceDisplay = obj.optString("priceDisplay").trim()
                val priceInr = obj.optInt("priceInr", parsePriceInr(priceDisplay))
                if (name.isBlank() || priceInr <= 0 || priceInr > bracket.maxPriceInr) continue
                list.add(
                    BestPricePhone(
                        modelName = name,
                        priceDisplay = priceDisplay.ifBlank { formatPriceInr(priceInr) },
                        priceInr = priceInr,
                        storeName = obj.optString("storeName").trim(),
                        imageUrl = sanitizeImageUrl(obj.optString("imageUrl")),
                        beebomUrl = obj.optString("beebomUrl").trim()
                    )
                )
            }
            if (list.isEmpty()) null else BestPhonesByPriceSnapshot(bracket, list, fetchedAt)
        } catch (_: Throwable) {
            null
        }
    }

    private fun precacheImages(phones: List<BestPricePhone>) {
        if (phones.isEmpty()) return
        try {
            val loader = appContext.imageLoader
            for (phone in phones) {
                val url = phone.imageUrl.trim()
                if (url.isBlank()) continue
                val req = ImageRequest.Builder(appContext)
                    .data(url)
                    .addHeader("User-Agent", MOBILE_USER_AGENT)
                    .size(160, 160)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
                loader.enqueue(req)
            }
        } catch (_: Throwable) {
        }
    }

    private fun safeLogW(msg: String) {
        try {
            Log.w(BEST_PRICE_TAG, msg)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val PREFS_NAME = "glass_finder_best_phones_by_price_v1"
        const val TWELVE_HOURS_MS = 12L * 60L * 60L * 1000L
        const val HOME_PREVIEW_COUNT = 4
        const val BEEBOM_ORIGIN = "https://gadgets.beebom.com"
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val BLOCKED_HTML_REGEX = Regex(
            pattern = """\b(attention required|cf-challenge|challenge-platform|just a moment|access denied|verify you are human|captcha|px-captcha|forbidden)\b""",
            option = RegexOption.IGNORE_CASE
        )

        @Volatile
        private var INSTANCE: BestPhonesByPriceRepository? = null

        fun getInstance(context: Context): BestPhonesByPriceRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BestPhonesByPriceRepository(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        internal fun createForTesting(
            context: Context,
            prefsName: String,
            clock: () -> Long = { System.currentTimeMillis() },
            htmlFetcher: (String) -> HtmlFetchOutcome
        ): BestPhonesByPriceRepository {
            return BestPhonesByPriceRepository(
                context = context,
                prefsName = prefsName,
                clock = clock,
                htmlFetcher = htmlFetcher
            )
        }

        private fun prefKeyFor(bracket: PriceBracketOption): String {
            return "bracket_${bracket.maxPriceInr}"
        }

        internal fun parsePriceInr(raw: String): Int {
            val digits = raw.filter { it.isDigit() }
            if (digits.isBlank()) return 0
            return digits.toIntOrNull() ?: 0
        }

        internal fun formatPriceInr(priceInr: Int): String {
            if (priceInr <= 0) return ""
            val str = priceInr.toString()
            if (str.length <= 3) return "₹$str"
            val last3 = str.takeLast(3)
            val rest = str.dropLast(3)
            val grouped = buildString {
                var count = 0
                for (i in rest.length - 1 downTo 0) {
                    append(rest[i])
                    count++
                    if (count == 2 && i > 0) {
                        append(',')
                        count = 0
                    }
                }
            }.reversed()
            return "₹$grouped,$last3"
        }

        internal fun parsePhonesFromHtml(html: String, maxPriceInr: Int): ParseOutcome {
            if (html.isBlank()) {
                return ParseOutcome.StructureChanged("Empty response body")
            }
            val doc = Jsoup.parse(html, BEEBOM_ORIGIN)
            val wrapper = doc.selectFirst("#listicle-mobiles-wrapper")

            val result = mutableListOf<BestPricePhone>()
            val seenModelKeys = HashSet<String>()

            fun addCandidate(
                rawName: String,
                rawPrice: String,
                rawUrl: String,
                rawImage: String,
                rawStore: String,
                rawSkuType: String,
                rawMarketStatus: String
            ) {
                if (rawSkuType.isNotBlank() && !rawSkuType.equals("mobile", ignoreCase = true)) {
                    return
                }
                if (rawMarketStatus.contains("upcoming", ignoreCase = true) ||
                    rawMarketStatus.contains("rumor", ignoreCase = true) ||
                    rawMarketStatus.contains("expected", ignoreCase = true)
                ) {
                    return
                }
                val cleanName = LatestLaunchesRepository.stripVariantSuffixes(rawName).trim()
                if (cleanName.isBlank()) return

                val priceInr = parsePriceInr(rawPrice)
                if (priceInr <= 0 || priceInr > maxPriceInr) return

                val canonical = LatestLaunchesRepository.canonicalModelKey(cleanName)
                if (canonical.isBlank() || !seenModelKeys.add(canonical)) return

                val formattedPrice = rawPrice.trim().takeIf { it.startsWith("₹") && it.any(Char::isDigit) }
                    ?: formatPriceInr(priceInr)
                val normalizedUrl = normalizeBeebomMobileUrl(rawUrl)
                if (normalizedUrl.isBlank()) return

                result.add(
                    BestPricePhone(
                        modelName = cleanName,
                        priceDisplay = formattedPrice,
                        priceInr = priceInr,
                        storeName = normalizeStoreName(rawStore),
                        imageUrl = sanitizeImageUrl(rawImage),
                        beebomUrl = normalizedUrl
                    )
                )
            }

            var detectedListMarker = false

            if (wrapper != null) {
                detectedListMarker = true
                val cards = wrapper.select("div[id^=listicle-card-], div[class*=_mobileCard_]")
                    .filter { card ->
                        // Avoid nested card wrappers double-counting the same card
                        card.parent()?.closest("div[id^=listicle-card-], div[class*=_mobileCard_]") == null
                    }
                for (card in cards) {
                    extractFromCardElement(card, ::addCandidate)
                }
            }

            if (result.isEmpty()) {
                // Fallback: top-level DOM cards or CompareButton astro-islands in page order
                val compareIslands = doc.select("astro-island[component-url*=CompareButton]")
                if (compareIslands.isNotEmpty()) {
                    detectedListMarker = true
                    for (island in compareIslands) {
                        val propsRaw = island.attr("props")
                        if (propsRaw.isBlank()) continue
                        try {
                            val propsObj = JSONObject(propsRaw)
                            val mobObj = astroVal(propsObj, "mobile") as? JSONObject ?: continue
                            val name = astroStr(mobObj, "name")
                            val price = astroStr(mobObj, "price")
                            val slug = astroStr(mobObj, "slug")
                            val skuType = astroStr(mobObj, "skuType")
                            val marketStatus = astroStr(mobObj, "marketStatus")
                            val titleImgObj = astroVal(mobObj, "titleImage") as? JSONObject
                            val imgUrl = titleImgObj?.let { astroStr(it, "url") }.orEmpty()
                            addCandidate(
                                rawName = name,
                                rawPrice = price,
                                rawUrl = slug,
                                rawImage = imgUrl,
                                rawStore = "",
                                rawSkuType = skuType,
                                rawMarketStatus = marketStatus
                            )
                        } catch (_: Throwable) {
                        }
                    }
                }
            }

            if (result.isEmpty() && !detectedListMarker) {
                return ParseOutcome.StructureChanged("No Best Phones by Price list found in Beebom HTML")
            }
            if (result.isEmpty()) {
                return ParseOutcome.StructureChanged("No valid phones within budget found on Beebom page")
            }

            return ParseOutcome.Success(result)
        }

        private fun extractFromCardElement(
            card: Element,
            onCandidate: (
                rawName: String,
                rawPrice: String,
                rawUrl: String,
                rawImage: String,
                rawStore: String,
                rawSkuType: String,
                rawMarketStatus: String
            ) -> Unit
        ) {
            var name = ""
            var price = ""
            var slugOrUrl = ""
            var imgUrl = ""
            var skuType = ""
            var marketStatus = ""
            var storeName = ""

            // 1. Prefer structured CompareButton astro-island inside the card
            val compareIsland = card.selectFirst("astro-island[component-url*=CompareButton]")
            if (compareIsland != null) {
                val propsRaw = compareIsland.attr("props")
                if (propsRaw.isNotBlank()) {
                    try {
                        val propsObj = JSONObject(propsRaw)
                        val mobObj = astroVal(propsObj, "mobile") as? JSONObject
                        if (mobObj != null) {
                            name = astroStr(mobObj, "name")
                            price = astroStr(mobObj, "price")
                            slugOrUrl = astroStr(mobObj, "slug")
                            skuType = astroStr(mobObj, "skuType")
                            marketStatus = astroStr(mobObj, "marketStatus")
                            val imgObj = astroVal(mobObj, "titleImage") as? JSONObject
                            if (imgObj != null) {
                                imgUrl = astroStr(imgObj, "url")
                            }
                        }
                    } catch (_: Throwable) {
                    }
                }
            }

            // 2. Supplement or fallback from card DOM elements
            val linkEl = card.selectFirst("h3 a[href], h2 a[href], a[href*=/mobile/]")
            if (name.isBlank() && linkEl != null) {
                name = linkEl.text().trim()
            }
            if (slugOrUrl.isBlank() && linkEl != null) {
                slugOrUrl = linkEl.attr("href").trim()
            }
            if (price.isBlank()) {
                price = card.selectFirst("[class*=_price_]")?.text()?.trim().orEmpty()
                if (price.isBlank()) {
                    val rupeeMatch = Regex("""₹\s*[0-9,]+""").find(card.text())
                    if (rupeeMatch != null) {
                        price = rupeeMatch.value.trim()
                    }
                }
            }
            if (marketStatus.isBlank()) {
                marketStatus = card.selectFirst("[class*=_marketStatus_]")?.text()?.trim().orEmpty()
            }
            if (imgUrl.isBlank()) {
                imgUrl = card.select("img[src]")
                    .asSequence()
                    .map { it.attr("src").trim() }
                    .firstOrNull { src ->
                        src.isNotBlank() &&
                            !src.contains("/stores/", ignoreCase = true) &&
                            !src.contains("logo", ignoreCase = true) &&
                            !src.endsWith(".svg", ignoreCase = true)
                    }
                    .orEmpty()
            }

            // 3. Optional store label from _gtsBuyNowBtn_ inside this card
            val buyIsland = card.selectFirst("astro-island[props*=_gtsBuyNowBtn_]")
            if (buyIsland != null) {
                val propsRaw = buyIsland.attr("props")
                try {
                    val propsObj = JSONObject(propsRaw)
                    val gtmParams = astroVal(propsObj, "gtmParams") as? JSONObject
                    val rawStore = gtmParams?.let { astroStr(it, "store_name") }.orEmpty()
                        .ifBlank { astroStr(propsObj, "dynamicValue") }
                    if (rawStore.isNotBlank()) {
                        storeName = rawStore
                    }
                } catch (_: Throwable) {
                }
            }

            onCandidate(name, price, slugOrUrl, imgUrl, storeName, skuType, marketStatus)
        }

        private fun astroVal(obj: JSONObject, key: String): Any? {
            if (!obj.has(key)) return null
            val raw = obj.opt(key)
            if (raw is JSONArray && raw.length() >= 2 && raw.optInt(0, -1) in 0..1) {
                return raw.opt(1)
            }
            return raw
        }

        private fun astroStr(obj: JSONObject, key: String): String {
            val v = astroVal(obj, key) ?: return ""
            return if (v === JSONObject.NULL) "" else v.toString().trim()
        }

        private fun normalizeBeebomMobileUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return ""
            return when {
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("/mobile/", ignoreCase = true) -> "$BEEBOM_ORIGIN$trimmed"
                trimmed.startsWith("/") -> "$BEEBOM_ORIGIN$trimmed"
                else -> "$BEEBOM_ORIGIN/mobile/$trimmed"
            }
        }

        internal fun sanitizeImageUrl(raw: String): String {
            val clean = raw.trim()
            if (clean.isBlank() || clean.contains("/stores/", ignoreCase = true)) return ""
            val abs = when {
                clean.startsWith("//") -> "https:$clean"
                clean.startsWith("/") -> "$BEEBOM_ORIGIN$clean"
                clean.startsWith("http://", ignoreCase = true) ||
                    clean.startsWith("https://", ignoreCase = true) -> clean
                else -> ""
            }
            return abs.replace(" ", "%20")
        }

        internal fun normalizeStoreName(raw: String): String {
            val s = raw.trim().lowercase(Locale.ROOT)
            return when {
                s.contains("amazon") -> "Amazon"
                s.contains("flipkart") -> "Flipkart"
                s.contains("croma") -> "Croma"
                s.contains("reliance") -> "Reliance Digital"
                s.contains("vijay") -> "Vijay Sales"
                else -> ""
            }
        }

        internal fun fetchLiveHtml(context: Context?, targetUrl: String): HtmlFetchOutcome {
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
                .url(targetUrl)
                .header("User-Agent", MOBILE_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-IN,en-US;q=0.9,en;q=0.8")
                .build()

            return try {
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

        private fun isBlockedHtml(html: String): Boolean {
            if (html.isBlank()) return false
            if (html.contains("listicle-mobiles-wrapper") || html.contains("CompareButton")) return false
            return BLOCKED_HTML_REGEX.containsMatchIn(html.take(5000))
        }
    }
}
