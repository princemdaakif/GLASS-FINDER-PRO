package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Immutable
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val DEAL_DETAILS_TAG = "DealDetailsRepo"

enum class DealSpecCategory(val id: String, val title: String) {
    DISPLAY("display", "Display"),
    PERFORMANCE("performance", "Performance"),
    CAMERA("camera", "Camera"),
    BATTERY("battery", "Battery"),
    RAM_STORAGE("ram_storage", "RAM and storage"),
    NETWORK("network", "Network"),
    BODY("body", "Body"),
    LAUNCH_DATE("launch_date", "Launch date")
}

@Immutable
data class DealSpecRow(
    val label: String,
    val value: String
)

@Immutable
data class DealSpecSection(
    val category: DealSpecCategory,
    val rows: List<DealSpecRow>
) {
    val title: String get() = category.title
    val id: String get() = category.id
}

@Immutable
data class BeebomDealDetails(
    val dealUrl: String,
    val modelName: String,
    val imageUrl: String = "",
    val priceDisplay: String = "",
    val storeName: String = "",
    val buyUrl: String? = null,
    val buyStoreName: String = "",
    val sections: List<DealSpecSection> = emptyList(),
    val fetchedAtMs: Long = 0L
)

@Immutable
data class ResolvedBuyTarget(
    val buttonLabel: String,
    val url: String,
    val storeName: String,
    val isDirectStoreLink: Boolean
)

enum class TargetStoreApp {
    AMAZON,
    FLIPKART,
    OTHER
}

data class StoreLaunchOutcome(
    val opened: Boolean,
    val launchedUrl: String,
    val usedStoreAppPackage: String? = null
)

sealed class DealDetailsFetchResult {
    data class Success(val details: BeebomDealDetails) : DealDetailsFetchResult()
    data class Blocked(val httpStatus: Int, val reason: String) : DealDetailsFetchResult()
    data class Failed(val reason: String) : DealDetailsFetchResult()
}

object StoreAppOpener {
    val AMAZON_PACKAGES = listOf(
        "in.amazon.mShop.android.shopping",
        "com.amazon.mShop.android.shopping"
    )
    val FLIPKART_PACKAGES = listOf(
        "com.flipkart.android"
    )

    fun detectTargetStore(url: String, storeHint: String = ""): TargetStoreApp {
        val u = url.lowercase(Locale.ROOT)
        val s = storeHint.lowercase(Locale.ROOT)
        return when {
            "amazon." in u || "amzn." in u || "amazon" in s -> TargetStoreApp.AMAZON
            "flipkart." in u || "fkrt." in u || "flipkart" in s -> TargetStoreApp.FLIPKART
            else -> TargetStoreApp.OTHER
        }
    }

    fun candidatePackages(targetStore: TargetStoreApp): List<String> {
        return when (targetStore) {
            TargetStoreApp.AMAZON -> AMAZON_PACKAGES
            TargetStoreApp.FLIPKART -> FLIPKART_PACKAGES
            TargetStoreApp.OTHER -> emptyList()
        }
    }

    /**
     * Resolves a direct package-targeted [Intent] if Amazon or Flipkart is installed on the device
     * and accepts this URL; returns `null` when browser fallback should be used.
     */
    fun resolveStoreAppIntent(context: Context, target: ResolvedBuyTarget): Intent? {
        val rawUrl = target.url.trim()
        if (rawUrl.isBlank()) return null
        val uri = Uri.parse(rawUrl)
        val store = detectTargetStore(rawUrl, target.storeName)
        val pm = context.packageManager
        for (pkg in candidatePackages(store)) {
            val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (appIntent.resolveActivity(pm) != null) {
                return appIntent
            }
        }
        return null
    }

    /**
     * Opens [target] verbatim (never modifying URL or query params) directly in Amazon/Flipkart
     * app when installed, falling back to browser Custom Tab or generic ACTION_VIEW.
     */
    fun openStoreBuyTarget(context: Context, target: ResolvedBuyTarget): StoreLaunchOutcome {
        val rawUrl = target.url.trim()
        if (rawUrl.isBlank()) {
            return StoreLaunchOutcome(opened = false, launchedUrl = rawUrl)
        }
        val uri = Uri.parse(rawUrl)

        val storeIntent = resolveStoreAppIntent(context, target)
        if (storeIntent != null) {
            try {
                context.startActivity(storeIntent)
                return StoreLaunchOutcome(
                    opened = true,
                    launchedUrl = rawUrl,
                    usedStoreAppPackage = storeIntent.`package`
                )
            } catch (_: Throwable) {
                // Fall through cleanly to browser fallback
            }
        }

        return try {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(true)
                .build()
            customTabsIntent.launchUrl(context, uri)
            StoreLaunchOutcome(opened = true, launchedUrl = rawUrl, usedStoreAppPackage = null)
        } catch (_: Throwable) {
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
                StoreLaunchOutcome(opened = true, launchedUrl = rawUrl, usedStoreAppPackage = null)
            } catch (_: Throwable) {
                StoreLaunchOutcome(opened = false, launchedUrl = rawUrl, usedStoreAppPackage = null)
            }
        }
    }
}

/**
 * Fetches, parses, and caches per-deal phone details, specs, and real Amazon/Flipkart Buy links
 * from Beebom phone pages (`https://gadgets.beebom.com/mobile/...`) using OkHttp + Jsoup.
 *
 * Rules enforced:
 * - Zero API keys, zero AI, zero hardcoded/guessed specs.
 * - Preserves exact Beebom `Buy On Amazon` / `Buy On Flipkart` store URLs without modifying parameters.
 * - Falls back to "Search on Amazon" / "Search on Flipkart" ONLY when no direct link exists on page.
 * - Caches parsed details persistently so revisiting any deal renders cached info immediately.
 */
class DealDetailsRepository internal constructor(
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

    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    }
    private val memoryCache = ConcurrentHashMap<String, BeebomDealDetails>()
    private val fetchLocks = ConcurrentHashMap<String, Mutex>()

    fun getCachedDetails(dealUrl: String): BeebomDealDetails? {
        val key = normalizeDealUrlKey(dealUrl)
        if (key.isBlank()) return null
        memoryCache[key]?.let { return it }

        val raw = prefs.getString(key, null) ?: return null
        val parsed = deserializeDetails(raw)
        if (parsed != null) {
            memoryCache[key] = parsed
        }
        return parsed
    }

    suspend fun getOrFetchDetails(
        deal: BestDealPhone,
        force: Boolean = false,
        maxAgeMs: Long = BestDealsRepository.SIX_HOURS_MS
    ): DealDetailsFetchResult = withContext(Dispatchers.IO) {
        val urlKey = normalizeDealUrlKey(deal.beebomDealUrl)
        if (urlKey.isBlank()) {
            return@withContext DealDetailsFetchResult.Failed("Missing deal page URL")
        }
        val lock = fetchLocks.getOrPut(urlKey) { Mutex() }
        lock.withLock {
            val now = clock()
            val cached = getCachedDetails(urlKey)
            if (!force && cached != null && cached.fetchedAtMs > 0L && (now - cached.fetchedAtMs) < maxAgeMs) {
                precacheHeroImage(cached.imageUrl)
                return@withLock DealDetailsFetchResult.Success(cached)
            }

            val outcome = try {
                if (htmlFetcher != null) {
                    htmlFetcher.invoke(urlKey)
                } else {
                    fetchLiveHtml(appContext, urlKey)
                }
            } catch (t: Throwable) {
                HtmlFetchOutcome.Error(t.message ?: "Network error")
            }

            when (outcome) {
                is HtmlFetchOutcome.Blocked -> {
                    safeLogW("Beebom blocked deal details (NOT bypassed) HTTP ${outcome.httpStatus}: $urlKey")
                    DealDetailsFetchResult.Blocked(outcome.httpStatus, outcome.reason)
                }
                is HtmlFetchOutcome.Error -> {
                    safeLogW("Deal details fetch failed for $urlKey: ${outcome.reason}")
                    DealDetailsFetchResult.Failed(outcome.reason)
                }
                is HtmlFetchOutcome.Ok -> {
                    val details = parseDealDetailsFromHtml(
                        html = outcome.html,
                        baseDeal = deal,
                        fetchedAtMs = now
                    )
                    if (details.sections.isEmpty() && details.buyUrl.isNullOrBlank()) {
                        return@withLock DealDetailsFetchResult.Failed("No readable specs or store link found on Beebom page")
                    }
                    memoryCache[urlKey] = details
                    saveDetails(urlKey, details)
                    precacheHeroImage(details.imageUrl)
                    DealDetailsFetchResult.Success(details)
                }
            }
        }
    }

    private fun precacheHeroImage(imageUrl: String) {
        val clean = imageUrl.trim()
        if (!clean.startsWith("https://", ignoreCase = true)) return
        try {
            val req = ImageRequest.Builder(appContext)
                .data(clean)
                .addHeader("User-Agent", BestDealsRepository.MOBILE_USER_AGENT)
                .size(512, 512)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
            appContext.imageLoader.enqueue(req)
        } catch (_: Throwable) {
        }
    }

    private fun saveDetails(urlKey: String, details: BeebomDealDetails) {
        try {
            val root = JSONObject().apply {
                put("dealUrl", details.dealUrl)
                put("modelName", details.modelName)
                put("imageUrl", details.imageUrl)
                put("priceDisplay", details.priceDisplay)
                put("storeName", details.storeName)
                put("buyUrl", details.buyUrl ?: "")
                put("buyStoreName", details.buyStoreName)
                put("fetchedAtMs", details.fetchedAtMs)
                val secArr = JSONArray()
                for (section in details.sections) {
                    val rowsArr = JSONArray()
                    for (row in section.rows) {
                        rowsArr.put(
                            JSONObject().apply {
                                put("label", row.label)
                                put("value", row.value)
                            }
                        )
                    }
                    secArr.put(
                        JSONObject().apply {
                            put("categoryId", section.category.id)
                            put("rows", rowsArr)
                        }
                    )
                }
                put("sections", secArr)
            }
            prefs.edit().putString(urlKey, root.toString()).apply()
        } catch (t: Throwable) {
            safeLogW("Failed saving deal details: ${t.message}")
        }
    }

    private fun deserializeDetails(raw: String): BeebomDealDetails? {
        return try {
            val root = JSONObject(raw)
            val secArr = root.optJSONArray("sections") ?: JSONArray()
            val sections = ArrayList<DealSpecSection>(secArr.length())
            for (i in 0 until secArr.length()) {
                val secObj = secArr.optJSONObject(i) ?: continue
                val catId = secObj.optString("categoryId", "")
                val cat = DealSpecCategory.entries.firstOrNull { it.id == catId } ?: continue
                val rowsArr = secObj.optJSONArray("rows") ?: continue
                val rows = ArrayList<DealSpecRow>(rowsArr.length())
                for (r in 0 until rowsArr.length()) {
                    val rowObj = rowsArr.optJSONObject(r) ?: continue
                    val label = rowObj.optString("label", "").trim()
                    val value = rowObj.optString("value", "").trim()
                    if (label.isNotEmpty() && isValidSpecValue(value)) {
                        rows.add(DealSpecRow(label, value))
                    }
                }
                if (rows.isNotEmpty()) {
                    sections.add(DealSpecSection(cat, rows))
                }
            }
            BeebomDealDetails(
                dealUrl = root.optString("dealUrl", ""),
                modelName = root.optString("modelName", ""),
                imageUrl = root.optString("imageUrl", ""),
                priceDisplay = root.optString("priceDisplay", ""),
                storeName = root.optString("storeName", ""),
                buyUrl = root.optString("buyUrl", "").takeIf { it.isNotBlank() },
                buyStoreName = root.optString("buyStoreName", ""),
                sections = sections,
                fetchedAtMs = root.optLong("fetchedAtMs", 0L)
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun safeLogW(msg: String) {
        try {
            Log.w(DEAL_DETAILS_TAG, msg)
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val PREFS_NAME = "glass_finder_deal_details_v1"

        private val BLOCKED_HTML_REGEX = Regex(
            """(?i)(?:just a moment\.\.\.|cf-browser-verification|challenges\.cloudflare\.com|access denied|attention required!|verify you are human|captcha|enable javascript and cookies)"""
        )
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        @Volatile
        private var instance: DealDetailsRepository? = null

        fun getInstance(context: Context): DealDetailsRepository {
            return instance ?: synchronized(this) {
                instance ?: DealDetailsRepository(context.applicationContext).also { instance = it }
            }
        }

        internal fun createForTesting(
            context: Context,
            prefsName: String,
            clock: () -> Long = { System.currentTimeMillis() },
            htmlFetcher: (String) -> HtmlFetchOutcome
        ): DealDetailsRepository {
            return DealDetailsRepository(
                context = context,
                prefsName = prefsName,
                clock = clock,
                htmlFetcher = htmlFetcher
            )
        }

        internal fun normalizeDealUrlKey(rawUrl: String): String {
            return rawUrl.trim()
        }

        /**
         * Resolves the exact Buy CTA label and destination URL from Beebom details + base deal:
         * - Uses the real unaltered store URL extracted from Beebom when present ("Buy on Amazon" / "Buy on Flipkart").
         * - Falls back to store search URL when no direct link exists on the page ("Search on Amazon" / "Search on Flipkart").
         */
        fun resolveBuyTarget(
            deal: BestDealPhone,
            details: BeebomDealDetails?
        ): ResolvedBuyTarget {
            val directUrl = details?.buyUrl?.trim()?.takeIf { isValidExternalStoreUrl(it) }
            if (directUrl != null) {
                val storeLabel = detectStoreDisplayName(
                    url = directUrl,
                    rawStore = details.buyStoreName.ifBlank { deal.storeName }
                )
                return ResolvedBuyTarget(
                    buttonLabel = "Buy on $storeLabel",
                    url = directUrl,
                    storeName = storeLabel,
                    isDirectStoreLink = true
                )
            }

            val fallbackStore = when {
                deal.storeName.contains("flipkart", ignoreCase = true) ||
                    details?.storeName?.contains("flipkart", ignoreCase = true) == true -> "Flipkart"
                else -> "Amazon"
            }
            val encodedModel = Uri.encode(deal.modelName.trim())
            val searchUrl = if (fallbackStore == "Flipkart") {
                "https://www.flipkart.com/search?q=$encodedModel"
            } else {
                "https://www.amazon.in/s?k=$encodedModel"
            }
            return ResolvedBuyTarget(
                buttonLabel = "Search on $fallbackStore",
                url = searchUrl,
                storeName = fallbackStore,
                isDirectStoreLink = false
            )
        }

        /**
         * Formats clean, plain shareable text for a phone deal (model, price, discount, store,
         * key highlight specs, and HTTPS store link). Uses no Markdown markers so it reads cleanly
         * in WhatsApp, SMS, and notes apps.
         */
        fun formatShareDealText(
            deal: BestDealPhone,
            details: BeebomDealDetails?,
            buyTarget: ResolvedBuyTarget? = null,
            launchDateLabel: String = ""
        ): String {
            val model = (details?.modelName?.ifBlank { deal.modelName } ?: deal.modelName).trim()
            val price = (details?.priceDisplay?.ifBlank { deal.priceDisplay } ?: deal.priceDisplay).trim()
            val store = (buyTarget?.storeName?.ifBlank { null }
                ?: details?.storeName?.ifBlank { null }
                ?: deal.storeName).trim()
            val cleanLaunch = launchDateLabel.trim()

            return buildString {
                if (model.isNotEmpty()) append(model)

                val summaryParts = buildList {
                    if (cleanLaunch.isNotEmpty()) add("Launched $cleanLaunch")
                    if (price.isNotEmpty()) add(price)
                    if (deal.discountPercent > 0) add("${deal.discountPercent}% off")
                    if (store.isNotEmpty() && (deal.discountPercent > 0 || price.isNotEmpty())) add("on $store")
                }
                if (summaryParts.isNotEmpty()) {
                    if (isNotEmpty()) appendLine()
                    append(summaryParts.joinToString(" • "))
                }

                val highlightCategories = listOf(
                    DealSpecCategory.DISPLAY,
                    DealSpecCategory.PERFORMANCE,
                    DealSpecCategory.CAMERA,
                    DealSpecCategory.BATTERY,
                    DealSpecCategory.RAM_STORAGE
                )
                val highlightLines = details?.sections.orEmpty()
                    .filter { it.category in highlightCategories && it.rows.isNotEmpty() }
                    .sortedBy { highlightCategories.indexOf(it.category) }
                    .mapNotNull { section ->
                        val firstRow = section.rows.firstOrNull { it.value.isNotBlank() } ?: return@mapNotNull null
                        "- ${section.title}: ${firstRow.value.trim()}"
                    }

                if (highlightLines.isNotEmpty()) {
                    appendLine()
                    appendLine()
                    highlightLines.forEachIndexed { idx, line ->
                        append(line)
                        if (idx < highlightLines.lastIndex) appendLine()
                    }
                }

                val link = buyTarget?.url?.trim()?.takeIf { it.startsWith("https://") }
                    ?: details?.buyUrl?.trim()?.takeIf { it.startsWith("https://") }
                if (link != null) {
                    appendLine()
                    appendLine()
                    append(link)
                }
            }.trim()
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
                .header("User-Agent", BestDealsRepository.MOBILE_USER_AGENT)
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
            if (html.contains("ScoreSection") || html.contains("SpecItemGroup") || html.contains("mobile")) return false
            return BLOCKED_HTML_REGEX.containsMatchIn(html.take(5000))
        }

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

        internal fun isValidExternalStoreUrl(rawUrl: String): Boolean {
            val s = rawUrl.trim()
            if (s.isBlank()) return false
            val lower = s.lowercase(Locale.ROOT)
            if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
            if ("gadgets.beebom.com" in lower || lower.startsWith("https://beebom.com")) return false
            return true
        }

        private fun detectStoreDisplayName(url: String, rawStore: String): String {
            val u = url.lowercase(Locale.ROOT)
            if ("amazon." in u || "amzn." in u) return "Amazon"
            if ("flipkart." in u || "fkrt." in u) return "Flipkart"
            val s = rawStore.replace(MULTI_SPACE_REGEX, " ").trim()
            return when {
                s.contains("amazon", ignoreCase = true) -> "Amazon"
                s.contains("flipkart", ignoreCase = true) -> "Flipkart"
                s.contains("croma", ignoreCase = true) -> "Croma"
                s.contains("reliance", ignoreCase = true) -> "Reliance Digital"
                s.contains("vijay", ignoreCase = true) -> "Vijay Sales"
                s.contains("tata", ignoreCase = true) -> "Tata CLiQ"
                s.isNotBlank() -> s
                else -> "Store"
            }
        }

        private fun isValidSpecValue(value: String): Boolean {
            val clean = value.replace('\u00A0', ' ').replace(MULTI_SPACE_REGEX, " ").trim()
            if (clean.isBlank()) return false
            return when (clean.lowercase(Locale.ROOT)) {
                "null", "undefined", "n/a", "na", "-", "--", "none", "tbd", "rumored" -> false
                else -> true
            }
        }

        private enum class GroupContext {
            GENERAL,
            DISPLAY,
            BODY,
            PROCESSOR,
            OS,
            MAIN_CAMERA,
            FRONT_CAMERA,
            BATTERY,
            MEMORY,
            NETWORK,
            CONNECTIVITY,
            FEATURES,
            UNKNOWN
        }

        private fun detectSpecGroupContext(
            names: List<String>,
            prevAnalyticsId: String
        ): GroupContext {
            val lowerNames = names.map { it.lowercase(Locale.ROOT) }
            val lowerId = prevAnalyticsId.lowercase(Locale.ROOT)

            return when {
                lowerNames.any { it.startsWith("main camera") || it == "rear camera" } -> GroupContext.MAIN_CAMERA
                lowerNames.any { it.startsWith("front camera") || it.startsWith("selfie camera") } -> GroupContext.FRONT_CAMERA
                lowerNames.any { it == "chipset" || it == "cpu" || it == "gpu" || it == "processor" } -> GroupContext.PROCESSOR
                lowerNames.any { it == "operating system" || it == "software updates" } -> GroupContext.OS
                lowerNames.any { it == "size" || it == "resolution" || it == "refresh rate" } -> GroupContext.DISPLAY
                lowerNames.any { it == "dimensions" || it == "weight" || it == "ip rating" || it == "build quality" || it == "ports" } -> GroupContext.BODY
                lowerNames.any { it == "capacity" || it == "charging" || it == "battery type" } -> GroupContext.BATTERY
                lowerNames.any { it == "ram" || it == "storage" || it == "card slot" || it == "expandable storage" } -> GroupContext.MEMORY
                lowerNames.any { it == "sim" || it == "2g bands" || it == "4g bands" || it == "5g bands" || it == "technology" } -> GroupContext.NETWORK
                lowerNames.any { it == "wlan" || it == "bluetooth" || it == "positioning" } -> GroupContext.CONNECTIVITY
                lowerNames.any { it == "fingerprint scanner" || it == "sensors" } -> GroupContext.FEATURES
                lowerNames.any { it == "availability" || it == "launch price" || it == "box contents" } -> GroupContext.GENERAL
                "display" in lowerId -> GroupContext.DISPLAY
                "body" in lowerId -> GroupContext.BODY
                "processor" in lowerId -> GroupContext.PROCESSOR
                "main-camera" in lowerId -> GroupContext.MAIN_CAMERA
                "front-camera" in lowerId || "selfie-camera" in lowerId -> GroupContext.FRONT_CAMERA
                "battery" in lowerId -> GroupContext.BATTERY
                "memory" in lowerId -> GroupContext.MEMORY
                "network" in lowerId -> GroupContext.NETWORK
                else -> GroupContext.UNKNOWN
            }
        }

        internal fun parseDealDetailsFromHtml(
            html: String,
            baseDeal: BestDealPhone,
            fetchedAtMs: Long = System.currentTimeMillis()
        ): BeebomDealDetails {
            val doc = Jsoup.parse(html, baseDeal.beebomDealUrl.ifBlank { BestDealsRepository.SOURCE_URL })
            val islands = doc.select("astro-island")

            var parsedTitle = ""
            var parsedPrice = ""
            var heroImage = ""
            var primaryGtsUrl: String? = null
            var primaryGtsStore = ""
            var gtsButtonUrl: String? = null
            var storeVariantsUrl: String? = null
            var storeVariantsName = ""
            var launchDateRaw = ""
            var availabilityDateRaw = ""

            val sectionRows = linkedMapOf<DealSpecCategory, MutableList<DealSpecRow>>()
            DealSpecCategory.entries.forEach { sectionRows[it] = mutableListOf() }
            val seenPerSection = HashMap<DealSpecCategory, HashSet<String>>()
            DealSpecCategory.entries.forEach { seenPerSection[it] = HashSet() }

            fun addSpecRow(category: DealSpecCategory, label: String, rawValue: String) {
                val cleanLabel = label.replace(MULTI_SPACE_REGEX, " ").trim()
                val cleanValue = rawValue.replace('\u00A0', ' ').replace(MULTI_SPACE_REGEX, " ").trim()
                if (cleanLabel.isEmpty() || !isValidSpecValue(cleanValue)) return
                val dedupKey = cleanLabel.lowercase(Locale.ROOT)
                val seen = seenPerSection[category] ?: return
                if (seen.add(dedupKey)) {
                    sectionRows[category]?.add(DealSpecRow(cleanLabel, cleanValue))
                }
            }

            var lastAnalyticsId = ""
            var modalDetailsFallback: JSONObject? = null

            for (island in islands) {
                val propsRaw = island.attr("props").trim()
                if (propsRaw.isBlank()) continue
                val propsObj = try {
                    JSONObject(propsRaw)
                } catch (_: Throwable) {
                    continue
                }

                // Track preceding section tracker ID if present
                val uniqueId = astroStr(propsObj, "myUniqueId")
                if (uniqueId.isNotBlank()) {
                    lastAnalyticsId = uniqueId
                }

                // 1. PdpMainHeroImage (high-res gallery design photo)
                if (heroImage.isBlank() && propsObj.has("gallery")) {
                    val galleryObj = astroVal(propsObj, "gallery") as? JSONObject
                    val imagesArr = galleryObj?.let { astroVal(it, "images") as? JSONArray }
                    if (imagesArr != null) {
                        for (i in 0 until imagesArr.length()) {
                            val elem = imagesArr.opt(i)
                            val obj = when {
                                elem is JSONArray && elem.length() >= 2 -> elem.optJSONObject(1)
                                elem is JSONObject -> elem
                                else -> null
                            } ?: continue
                            val cat = astroStr(obj, "category")
                            if (cat.equals("Design", ignoreCase = true) || heroImage.isBlank()) {
                                val norm = normalizeBeebomImageUrl(astroStr(obj, "url"))
                                if (norm.isNotBlank()) {
                                    heroImage = norm
                                    if (cat.equals("Design", ignoreCase = true)) break
                                }
                            }
                        }
                    }
                }

                // 2. ScoreSection ("mobile" object: primaryGTS, launchDate, availabilityDate, titleImage, price)
                if (propsObj.has("mobile")) {
                    val mobileObj = astroVal(propsObj, "mobile") as? JSONObject
                    if (mobileObj != null) {
                        if (parsedTitle.isBlank()) {
                            parsedTitle = astroStr(mobileObj, "name")
                        }
                        if (parsedPrice.isBlank()) {
                            parsedPrice = astroStr(mobileObj, "price")
                        }
                        if (heroImage.isBlank()) {
                            val titleImg = (astroVal(mobileObj, "titleImage") as? JSONObject)?.let { astroStr(it, "url") }.orEmpty()
                            heroImage = normalizeBeebomImageUrl(titleImg)
                        }
                        if (launchDateRaw.isBlank()) {
                            launchDateRaw = astroStr(mobileObj, "launchDate")
                        }
                        if (availabilityDateRaw.isBlank()) {
                            availabilityDateRaw = astroStr(mobileObj, "availabilityDate")
                        }
                        val gtsObj = astroVal(mobileObj, "primaryGTS") as? JSONObject
                        if (gtsObj != null) {
                            val candidateLink = astroStr(gtsObj, "link")
                            if (isValidExternalStoreUrl(candidateLink) && primaryGtsUrl == null) {
                                primaryGtsUrl = candidateLink
                                primaryGtsStore = astroStr(gtsObj, "displayName").ifBlank { astroStr(gtsObj, "name") }
                            }
                        }
                    }
                }

                // 3. _gtsLink_ ("Buy On Amazon" / "Buy On Flipkart" button component)
                val className = astroStr(propsObj, "className")
                if (className.contains("_gtsLink_", ignoreCase = true) && gtsButtonUrl == null) {
                    val href = astroStr(propsObj, "href")
                    if (isValidExternalStoreUrl(href)) {
                        gtsButtonUrl = href
                    }
                }

                // 4. StoreVariantsAndDataComponent ("storesData") fallback store link
                if (propsObj.has("storesData") && storeVariantsUrl == null) {
                    val storesArr = astroVal(propsObj, "storesData") as? JSONArray
                    if (storesArr != null) {
                        var firstFallbackUrl: String? = null
                        var firstFallbackName = ""
                        for (sIdx in 0 until storesArr.length()) {
                            val storeElem = storesArr.opt(sIdx)
                            val storeObj = when {
                                storeElem is JSONArray && storeElem.length() >= 2 -> storeElem.optJSONObject(1)
                                storeElem is JSONObject -> storeElem
                                else -> null
                            } ?: continue
                            val sDisplay = astroStr(storeObj, "displayName").ifBlank { astroStr(storeObj, "name") }
                            val variantsArr = astroVal(storeObj, "variants") as? JSONArray ?: continue
                            for (vIdx in 0 until variantsArr.length()) {
                                val vElem = variantsArr.opt(vIdx)
                                val vObj = when {
                                    vElem is JSONArray && vElem.length() >= 2 -> vElem.optJSONObject(1)
                                    vElem is JSONObject -> vElem
                                    else -> null
                                } ?: continue
                                val link = astroStr(vObj, "link")
                                if (!isValidExternalStoreUrl(link)) continue
                                val isPrimary = astroVal(vObj, "isPrimaryVariant") as? Boolean == true
                                val matchesBaseStore = baseDeal.storeName.isNotBlank() &&
                                    sDisplay.contains(baseDeal.storeName, ignoreCase = true)
                                if (firstFallbackUrl == null) {
                                    firstFallbackUrl = link
                                    firstFallbackName = sDisplay
                                }
                                if (matchesBaseStore || isPrimary) {
                                    storeVariantsUrl = link
                                    storeVariantsName = sDisplay
                                    break
                                }
                            }
                            if (storeVariantsUrl != null) break
                        }
                        if (storeVariantsUrl == null && firstFallbackUrl != null) {
                            storeVariantsUrl = firstFallbackUrl
                            storeVariantsName = firstFallbackName
                        }
                    }
                }

                // 5. KeySpecDetailModal fallback JSON (saved in case full SpecItemGroup isn't present)
                if (modalDetailsFallback == null && propsObj.has("details")) {
                    modalDetailsFallback = astroVal(propsObj, "details") as? JSONObject
                }

                // 6. SpecItemGroup full specification accordion sections
                val validSpecs = astroVal(propsObj, "validSpecs") as? JSONArray ?: continue
                val pairs = ArrayList<Pair<String, String>>(validSpecs.length())
                for (i in 0 until validSpecs.length()) {
                    val elem = validSpecs.opt(i)
                    val itemObj = when {
                        elem is JSONArray && elem.length() >= 2 -> elem.optJSONObject(1)
                        elem is JSONObject -> elem
                        else -> null
                    } ?: continue
                    val specName = astroStr(itemObj, "name")
                    val specValue = astroStr(itemObj, "value")
                    if (specName.isNotBlank() && isValidSpecValue(specValue)) {
                        pairs.add(specName to specValue)
                    }
                }
                if (pairs.isEmpty()) continue

                val ctx = detectSpecGroupContext(pairs.map { it.first }, lastAnalyticsId)
                when (ctx) {
                    GroupContext.DISPLAY -> {
                        for ((name, value) in pairs) {
                            when (name.lowercase(Locale.ROOT)) {
                                "type", "size", "resolution", "refresh rate", "brightness",
                                "peak brightness", "protection", "screen protection" ->
                                    addSpecRow(DealSpecCategory.DISPLAY, name, value)
                            }
                        }
                    }
                    GroupContext.PROCESSOR -> {
                        for ((name, value) in pairs) {
                            when (name.lowercase(Locale.ROOT)) {
                                "chipset", "processor", "cpu", "gpu" ->
                                    addSpecRow(DealSpecCategory.PERFORMANCE, name, value)
                            }
                        }
                    }
                    GroupContext.OS -> {
                        for ((name, value) in pairs) {
                            when (name.lowercase(Locale.ROOT)) {
                                "operating system", "os", "software updates" ->
                                    addSpecRow(DealSpecCategory.PERFORMANCE, name, value)
                            }
                        }
                    }
                    GroupContext.MAIN_CAMERA -> {
                        for ((name, value) in pairs) {
                            val cleanLabel = when (name.lowercase(Locale.ROOT)) {
                                "features" -> "Rear Features"
                                "video" -> "Rear Video"
                                else -> name
                            }
                            addSpecRow(DealSpecCategory.CAMERA, cleanLabel, value)
                        }
                    }
                    GroupContext.FRONT_CAMERA -> {
                        for ((name, value) in pairs) {
                            val cleanLabel = when (name.lowercase(Locale.ROOT)) {
                                "features" -> "Front Features"
                                "video" -> "Front Video"
                                else -> name
                            }
                            addSpecRow(DealSpecCategory.CAMERA, cleanLabel, value)
                        }
                    }
                    GroupContext.BATTERY -> {
                        for ((name, value) in pairs) {
                            when (name.lowercase(Locale.ROOT)) {
                                "capacity", "charging", "battery type" ->
                                    addSpecRow(DealSpecCategory.BATTERY, name, value)
                            }
                        }
                    }
                    GroupContext.MEMORY -> {
                        for ((name, value) in pairs) {
                            when (name.lowercase(Locale.ROOT)) {
                                "ram", "storage", "card slot", "expandable storage" ->
                                    addSpecRow(DealSpecCategory.RAM_STORAGE, name, value)
                            }
                        }
                    }
                    GroupContext.NETWORK -> {
                        for ((name, value) in pairs) {
                            when (name.lowercase(Locale.ROOT)) {
                                "sim", "technology", "2g bands", "3g bands", "4g bands", "5g bands", "speed" ->
                                    addSpecRow(DealSpecCategory.NETWORK, name, value)
                            }
                        }
                    }
                    GroupContext.BODY -> {
                        for ((name, value) in pairs) {
                            when (name.lowercase(Locale.ROOT)) {
                                "dimensions", "weight", "front", "back", "side",
                                "build quality", "build", "ports", "ip rating", "speaker" ->
                                    addSpecRow(DealSpecCategory.BODY, name, value)
                            }
                        }
                    }
                    GroupContext.GENERAL -> {
                        for ((name, value) in pairs) {
                            if (name.equals("Availability", ignoreCase = true) && availabilityDateRaw.isBlank()) {
                                availabilityDateRaw = value
                            }
                        }
                    }
                    GroupContext.CONNECTIVITY,
                    GroupContext.FEATURES,
                    GroupContext.UNKNOWN -> Unit
                }
            }

            // DOM Buy link fallback if SSR rendered direct <a class="*_gtsLink_*" href="...">
            if (primaryGtsUrl == null && gtsButtonUrl == null) {
                val domGtsHref = doc.selectFirst("a[class*=_gtsLink_][href]")?.attr("href").orEmpty()
                if (isValidExternalStoreUrl(domGtsHref)) {
                    gtsButtonUrl = domGtsHref
                }
            }

            // Launch date & availability rows (never invent dates)
            val parsedLaunch = LatestLaunchesRepository.parseReleaseDate(launchDateRaw)?.second
                ?: launchDateRaw.takeIf { isValidSpecValue(it) }
            val parsedAvailability = LatestLaunchesRepository.parseReleaseDate(availabilityDateRaw)?.second
                ?: availabilityDateRaw.takeIf { isValidSpecValue(it) }
            if (!parsedLaunch.isNullOrBlank()) {
                addSpecRow(DealSpecCategory.LAUNCH_DATE, "Launch Date", parsedLaunch)
            }
            if (!parsedAvailability.isNullOrBlank() &&
                !parsedAvailability.equals(parsedLaunch, ignoreCase = true)
            ) {
                addSpecRow(DealSpecCategory.LAUNCH_DATE, "Availability", parsedAvailability)
            }

            // Fill any missing core sections from KeySpecDetailModal if SpecItemGroup missed them
            if (modalDetailsFallback != null) {
                populateModalFallbacks(modalDetailsFallback, ::addSpecRow)
            }

            // Choose best verified external Buy URL (primaryGTS -> _gtsLink_ button -> storeVariants)
            val resolvedBuyUrl = gtsButtonUrl ?: primaryGtsUrl ?: storeVariantsUrl
            val resolvedBuyStore = if (resolvedBuyUrl != null) {
                detectStoreDisplayName(
                    url = resolvedBuyUrl,
                    rawStore = primaryGtsStore.ifBlank { storeVariantsName }.ifBlank { baseDeal.storeName }
                )
            } else {
                ""
            }

            val orderedSections = DealSpecCategory.entries.mapNotNull { cat ->
                val rows = sectionRows[cat].orEmpty()
                if (rows.isEmpty()) null else DealSpecSection(cat, rows)
            }

            val cleanModelName = baseDeal.modelName.ifBlank {
                LatestLaunchesRepository.stripVariantSuffixes(parsedTitle)
            }

            return BeebomDealDetails(
                dealUrl = baseDeal.beebomDealUrl,
                modelName = cleanModelName,
                imageUrl = heroImage.ifBlank { baseDeal.imageUrl },
                priceDisplay = parsedPrice.ifBlank { baseDeal.priceDisplay },
                storeName = resolvedBuyStore.ifBlank { baseDeal.storeName },
                buyUrl = resolvedBuyUrl,
                buyStoreName = resolvedBuyStore,
                sections = orderedSections,
                fetchedAtMs = fetchedAtMs
            )
        }

        private fun populateModalFallbacks(
            detailsObj: JSONObject,
            addSpecRow: (DealSpecCategory, String, String) -> Unit
        ) {
            fun rowsFor(key: String): List<Pair<String, String>> {
                val section = astroVal(detailsObj, key) as? JSONObject ?: return emptyList()
                val title = astroStr(section, "title")
                val out = mutableListOf<Pair<String, String>>()
                if (isValidSpecValue(title)) {
                    out.add(key to title)
                }
                val rows = astroVal(section, "rows") as? JSONArray ?: return out
                for (i in 0 until rows.length()) {
                    val elem = rows.opt(i)
                    val rObj = when {
                        elem is JSONArray && elem.length() >= 2 -> elem.optJSONObject(1)
                        elem is JSONObject -> elem
                        else -> null
                    } ?: continue
                    val rTitle = astroStr(rObj, "title")
                    val valuesArr = astroVal(rObj, "values") as? JSONArray
                    val joined = buildString {
                        if (valuesArr != null) {
                            for (v in 0 until valuesArr.length()) {
                                val vItem = valuesArr.opt(v)
                                val txt = when {
                                    vItem is JSONArray && vItem.length() >= 2 -> vItem.opt(1)?.toString().orEmpty()
                                    vItem != null && vItem !== JSONObject.NULL -> vItem.toString()
                                    else -> ""
                                }.trim()
                                if (txt.isNotEmpty()) {
                                    if (isNotEmpty()) append(", ")
                                    append(txt)
                                }
                            }
                        }
                    }
                    if (rTitle.isNotBlank() && isValidSpecValue(joined)) {
                        out.add(rTitle to joined)
                    }
                }
                return out
            }

            rowsFor("Display").forEach { (k, v) ->
                if (!k.equals("Body", ignoreCase = true) && !k.equals("IP rating", ignoreCase = true)) {
                    val label = if (k == "Display") "Size" else k
                    addSpecRow(DealSpecCategory.DISPLAY, label, v)
                } else {
                    addSpecRow(DealSpecCategory.BODY, k, v)
                }
            }
            rowsFor("Processor").forEach { (k, v) ->
                val label = if (k == "Processor") "Chipset" else k
                addSpecRow(DealSpecCategory.PERFORMANCE, label, v)
            }
            rowsFor("OS").forEach { (k, v) ->
                val label = if (k == "OS") "Operating System" else k
                addSpecRow(DealSpecCategory.PERFORMANCE, label, v)
            }
            rowsFor("Rear Camera").forEach { (k, v) ->
                addSpecRow(DealSpecCategory.CAMERA, k, v)
            }
            rowsFor("Front Camera").forEach { (k, v) ->
                addSpecRow(DealSpecCategory.CAMERA, k, v)
            }
            rowsFor("Battery").forEach { (k, v) ->
                val label = if (k == "Battery") "Capacity" else k
                addSpecRow(DealSpecCategory.BATTERY, label, v)
            }
            rowsFor("RAM/Storage").forEach { (k, v) ->
                if (k != "RAM/Storage") {
                    addSpecRow(DealSpecCategory.RAM_STORAGE, k, v)
                }
            }
        }
    }
}
