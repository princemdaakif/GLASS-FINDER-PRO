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
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private const val LATEST_LAUNCHES_TAG = "LatestLaunchesRepo"

@Immutable
data class LatestLaunchPhone(
    val modelName: String,
    val launchDateDisplay: String,
    val launchDateEpochDay: Long,
    val imageUrl: String = ""
)

@Immutable
data class LatestLaunchesSnapshot(
    val phones: List<LatestLaunchPhone> = emptyList(),
    val fetchedAtMs: Long = 0L
)

sealed class LatestLaunchesFetchResult {
    data class Success(val snapshot: LatestLaunchesSnapshot) : LatestLaunchesFetchResult()
    data class Blocked(val httpStatus: Int, val reason: String) : LatestLaunchesFetchResult()
    data class MissingDates(val reason: String) : LatestLaunchesFetchResult()
    data class StructureChanged(val reason: String) : LatestLaunchesFetchResult()
    data class Failed(val reason: String) : LatestLaunchesFetchResult()
}

/**
 * Fetches and caches the top 10 newest launched phones from Beebom
 * (`https://gadgets.beebom.com/latest-mobile-phones`) using OkHttp + Jsoup.
 *
 * Rules enforced:
 * - Zero API keys, tokens, AI, or hardcoded/invented model names.
 * - Parses Beebom's verified live Astro island data (`astro-island[props*=initialMobiles]`)
 *   with DOM card fallback (`div.mobile-item`).
 * - Keeps only launched phones dated today or earlier, sorted newest-first, one entry per model.
 * - Never bypasses blocks/captchas; detects and reports blocked or changed pages honestly while
 *   preserving the previously saved list.
 * - Pre-caches phone photos via Coil disk cache for offline availability.
 */
class LatestLaunchesRepository internal constructor(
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
    val snapshot: StateFlow<LatestLaunchesSnapshot> = _snapshot.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _statusWarning = MutableStateFlow<String?>(null)
    val statusWarning: StateFlow<String?> = _statusWarning.asStateFlow()

    fun hasSavedLaunches(): Boolean = _snapshot.value.phones.isNotEmpty()

    fun clearStatusWarning() {
        _statusWarning.value = null
    }

    /**
     * Refreshes the Latest Launches list if no list is saved or if the last fetch was at least
     * [maxAgeMs] ago (default: 6 hours on startup, 24 hours on daily worker).
     * Replaces saved data ONLY after a valid, non-empty parse.
     */
    suspend fun refreshIfStale(
        force: Boolean = false,
        maxAgeMs: Long = SIX_HOURS_MS
    ): LatestLaunchesFetchResult = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val current = _snapshot.value
            val now = clock()
            if (!force && current.phones.isNotEmpty() && current.fetchedAtMs > 0L && (now - current.fetchedAtMs) < maxAgeMs) {
                precacheLaunchImages(current.phones)
                return@withLock LatestLaunchesFetchResult.Success(current)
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
                        val warningMsg = "Beebom blocked Latest Launches (HTTP ${fetchOutcome.httpStatus}). Keeping saved list."
                        safeLogW("Beebom blocked request (NOT bypassed): HTTP ${fetchOutcome.httpStatus} - ${fetchOutcome.reason}")
                        _statusWarning.value = warningMsg
                        LatestLaunchesFetchResult.Blocked(fetchOutcome.httpStatus, fetchOutcome.reason)
                    }
                    is HtmlFetchOutcome.Error -> {
                        safeLogW("Latest launches fetch failed (keeping saved list): ${fetchOutcome.reason}")
                        LatestLaunchesFetchResult.Failed(fetchOutcome.reason)
                    }
                    is HtmlFetchOutcome.Ok -> {
                        val todayIndiaEpochDay = currentIndiaEpochDay(now)
                        when (val parsed = parseLatestLaunchesFromHtml(fetchOutcome.html, todayIndiaEpochDay)) {
                            is ParseOutcome.Success -> {
                                val updated = LatestLaunchesSnapshot(
                                    phones = parsed.phones.take(MAX_LATEST_LAUNCHES),
                                    fetchedAtMs = now
                                )
                                saveSnapshot(updated)
                                _snapshot.value = updated
                                _statusWarning.value = null
                                precacheLaunchImages(updated.phones)
                                safeLogI("Saved ${updated.phones.size} Beebom latest launches: ${updated.phones.joinToString { "${it.modelName} (${it.launchDateDisplay})" }}")
                                LatestLaunchesFetchResult.Success(updated)
                            }
                            is ParseOutcome.MissingDates -> {
                                val warningMsg = "Beebom Latest Launches page has no readable dates. Keeping saved list."
                                safeLogW("Beebom latest launches missing dates: ${parsed.reason}")
                                _statusWarning.value = warningMsg
                                LatestLaunchesFetchResult.MissingDates(parsed.reason)
                            }
                            is ParseOutcome.StructureChanged -> {
                                val warningMsg = "Beebom Latest Launches page layout changed. Keeping saved list."
                                safeLogW("Beebom page structure changed: ${parsed.reason}")
                                _statusWarning.value = warningMsg
                                LatestLaunchesFetchResult.StructureChanged(parsed.reason)
                            }
                            is ParseOutcome.Empty -> {
                                safeLogW("Latest launches parse returned empty list (keeping saved list): ${parsed.reason}")
                                LatestLaunchesFetchResult.Failed(parsed.reason)
                            }
                        }
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun precacheLaunchImages(phones: List<LatestLaunchPhone>) {
        if (phones.isEmpty()) return
        try {
            val loader = appContext.imageLoader
            for (phone in phones) {
                val url = phone.imageUrl.trim()
                if (!url.startsWith("https://", ignoreCase = true)) continue
                val req = ImageRequest.Builder(appContext)
                    .data(url)
                    .addHeader("User-Agent", MOBILE_USER_AGENT)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
                loader.enqueue(req)
            }
        } catch (_: Throwable) {
        }
    }

    private fun saveSnapshot(snapshot: LatestLaunchesSnapshot) {
        if (snapshot.phones.isEmpty()) return
        try {
            val arr = JSONArray()
            for (phone in snapshot.phones.take(MAX_LATEST_LAUNCHES)) {
                arr.put(
                    JSONObject().apply {
                        put("modelName", phone.modelName)
                        put("launchDateDisplay", phone.launchDateDisplay)
                        put("launchDateEpochDay", phone.launchDateEpochDay)
                        put("imageUrl", phone.imageUrl)
                    }
                )
            }
            val root = JSONObject().apply {
                put("fetchedAtMs", snapshot.fetchedAtMs)
                put("phones", arr)
            }
            prefs.edit().putString(KEY_SNAPSHOT_JSON, root.toString()).apply()
        } catch (t: Throwable) {
            safeLogW("Failed saving latest launches snapshot: ${t.message}")
        }
    }

    private fun loadSavedSnapshot(): LatestLaunchesSnapshot {
        return try {
            val raw = prefs.getString(KEY_SNAPSHOT_JSON, null) ?: return LatestLaunchesSnapshot()
            val root = JSONObject(raw)
            val fetchedAtMs = root.optLong("fetchedAtMs", 0L)
            val arr = root.optJSONArray("phones") ?: return LatestLaunchesSnapshot()
            val phones = ArrayList<LatestLaunchPhone>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("modelName", "").trim()
                val dateDisp = obj.optString("launchDateDisplay", "").trim()
                val epochDay = obj.optLong("launchDateEpochDay", Long.MIN_VALUE)
                val imgUrl = obj.optString("imageUrl", "").trim()
                if (name.isNotEmpty() && dateDisp.isNotEmpty() && epochDay != Long.MIN_VALUE) {
                    phones.add(
                        LatestLaunchPhone(
                            modelName = name,
                            launchDateDisplay = dateDisp,
                            launchDateEpochDay = epochDay,
                            imageUrl = imgUrl
                        )
                    )
                }
            }
            LatestLaunchesSnapshot(
                phones = phones.take(MAX_LATEST_LAUNCHES),
                fetchedAtMs = fetchedAtMs
            )
        } catch (_: Throwable) {
            LatestLaunchesSnapshot()
        }
    }

    private fun safeLogI(msg: String) {
        try {
            Log.i(LATEST_LAUNCHES_TAG, msg)
        } catch (_: Throwable) {
        }
    }

    private fun safeLogW(msg: String) {
        try {
            Log.w(LATEST_LAUNCHES_TAG, msg)
        } catch (_: Throwable) {
        }
    }

    internal sealed class ParseOutcome {
        data class Success(val phones: List<LatestLaunchPhone>) : ParseOutcome()
        data class MissingDates(val reason: String) : ParseOutcome()
        data class StructureChanged(val reason: String) : ParseOutcome()
        data class Empty(val reason: String) : ParseOutcome()
    }

    companion object {
        const val SOURCE_URL = "https://gadgets.beebom.com/latest-mobile-phones"
        const val MAX_LATEST_LAUNCHES = 10
        const val SIX_HOURS_MS = 6L * 60L * 60L * 1000L
        const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
        private const val PREFS_NAME = "glass_finder_latest_launches_v2"
        private const val KEY_SNAPSHOT_JSON = "latest_launches_snapshot"

        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val TABLET_TITLE_REGEX = Regex(
            """(?i)\b(?:tab|tablet|ipad|pad)\b"""
        )
        private val UPCOMING_OR_RUMOURED_REGEX = Regex(
            """(?i)\b(?:upcoming|rumou?red|expected|not\s+released|not\s+launched|unreleased|unofficial|coming\s+soon|to\s+be\s+launched|leaked|discontinued)\b"""
        )
        private val LAUNCHED_OR_IN_STOCK_STATUS_REGEX = Regex(
            """(?i)\b(?:launched|in\s+stock|available)\b"""
        )
        private val BLOCKED_HTML_REGEX = Regex(
            """(?i)(?:just a moment\.\.\.|cf-browser-verification|challenges\.cloudflare\.com|access denied|attention required!|verify you are human|captcha|enable javascript and cookies)"""
        )
        private val ISO_DATE_PREFIX_REGEX = Regex("""^(\d{4})-(\d{2})-(\d{2})\b""")
        private val LAUNCHED_ON_DOM_REGEX = Regex(
            """(?i)launched\s+on\s*:\s*([0-9]{1,2}\s+[A-Za-z]+,?\s+[0-9]{4}|[A-Za-z]+\s+[0-9]{1,2},?\s+[0-9]{4}|\d{4}-\d{2}-\d{2})"""
        )
        private val GENERIC_DATE_TEXT_REGEX = Regex(
            """(?i)\b([0-9]{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*,?\s+20\d{2})\b"""
        )

        private val PAREN_MEMORY_REGEX = Regex(
            """(?i)\s*\([^)]*(?:\b\d+\s*(?:gb|tb|mb)\b|\bram\b|\brom\b|\bstorage\b)[^)]*\)"""
        )
        private val RAM_STORAGE_PAIR_REGEX = Regex(
            """(?i)\s+\d+\s*gb\s*(?:ram\s*)?[/+,\-]\s*\d+\s*(?:gb|tb)(?:\s*(?:rom|storage))?\b"""
        )
        private val TRAILING_RAM_REGEX = Regex(
            """(?i)(?:\s+\d+\s*(?:gb|mb)\s*ram\b)+$"""
        )
        private val TRAILING_STORAGE_REGEX = Regex(
            """(?i)(?:\s+\d+\s*(?:gb|tb)(?:\s*(?:rom|storage))?\b)+$"""
        )
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
        private val CANONICAL_MODEL_KEY_REGEX = Regex("""[^a-z0-9+]+""")

        private val DATE_PATTERNS = listOf(
            "d MMM, yyyy",
            "dd MMM, yyyy",
            "d MMM yyyy",
            "dd MMM yyyy",
            "d MMMM, yyyy",
            "dd MMMM, yyyy",
            "d MMMM yyyy",
            "dd MMMM yyyy",
            "MMM d, yyyy",
            "MMMM d, yyyy",
            "yyyy-MM-dd"
        )

        @Volatile
        private var instance: LatestLaunchesRepository? = null

        fun getInstance(context: Context): LatestLaunchesRepository {
            return instance ?: synchronized(this) {
                instance ?: LatestLaunchesRepository(context.applicationContext).also { instance = it }
            }
        }

        internal fun createForTesting(
            context: Context,
            prefsName: String,
            clock: () -> Long,
            htmlFetcher: () -> HtmlFetchOutcome
        ): LatestLaunchesRepository {
            return LatestLaunchesRepository(
                context = context,
                prefsName = prefsName,
                clock = clock,
                htmlFetcher = htmlFetcher
            )
        }

        internal fun currentIndiaEpochDay(nowMs: Long = System.currentTimeMillis()): Long {
            val ist = TimeZone.getTimeZone("Asia/Kolkata")
            val cal = Calendar.getInstance(ist).apply {
                timeInMillis = nowMs
            }
            return epochDayFromYmd(
                year = cal.get(Calendar.YEAR),
                monthZeroBased = cal.get(Calendar.MONTH),
                dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
            )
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
                // Retry transient IO/5xx errors with fresh connections, but DO NOT retry/bypass 401/403/429 blocks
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
            if (html.contains("mobile-item") || html.contains("initialMobiles")) return false
            val head = html.take(5000)
            return BLOCKED_HTML_REGEX.containsMatchIn(head)
        }

        internal fun stripVariantSuffixes(rawTitle: String): String {
            var s = rawTitle.replace('\u00A0', ' ').trim()
            if (s.isEmpty()) return ""
            s = PAREN_MEMORY_REGEX.replace(s, " ")
            s = RAM_STORAGE_PAIR_REGEX.replace(s, " ")
            var previous: String
            do {
                previous = s
                s = TRAILING_RAM_REGEX.replace(s, "").trim()
                s = TRAILING_STORAGE_REGEX.replace(s, "").trim()
            } while (s != previous)
            return s.replace(MULTI_SPACE_REGEX, " ").trim()
        }

        internal fun canonicalModelKey(cleanModelName: String): String {
            return CANONICAL_MODEL_KEY_REGEX.replace(
                cleanModelName.lowercase(Locale.ROOT),
                ""
            )
        }

        internal fun parseReleaseDate(rawDateText: String): Pair<Long, String>? {
            val trimmedRaw = rawDateText.replace('\u00A0', ' ').trim()
            if (trimmedRaw.isEmpty()) return null

            ISO_DATE_PREFIX_REGEX.find(trimmedRaw)?.let { m ->
                val y = m.groupValues[1].toIntOrNull()
                val mon = m.groupValues[2].toIntOrNull()
                val d = m.groupValues[3].toIntOrNull()
                if (y != null && mon != null && d != null && y in 2015..2035 && mon in 1..12 && d in 1..31) {
                    val utc = TimeZone.getTimeZone("UTC")
                    val cal = Calendar.getInstance(utc).apply {
                        clear()
                        set(y, mon - 1, d, 0, 0, 0)
                    }
                    val epochDay = cal.timeInMillis / 86_400_000L
                    val displayFmt = SimpleDateFormat("d MMM, yyyy", Locale.ENGLISH).apply {
                        timeZone = utc
                    }
                    return epochDay to displayFmt.format(cal.time)
                }
            }

            val cleaned = trimmedRaw
                .replace(Regex("""(?i)^launched\s+on\s*:\s*"""), "")
                .replace(Regex("""(?i)^release\s*:\s*"""), "")
                .replace(Regex("""(?i)^launched\s*:\s*"""), "")
                .replace(Regex("""(\d+)(st|nd|rd|th)\b""", RegexOption.IGNORE_CASE), "$1")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
            if (cleaned.isEmpty()) return null

            val utc = TimeZone.getTimeZone("UTC")
            for (pattern in DATE_PATTERNS) {
                try {
                    val sdf = SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                        isLenient = false
                        timeZone = utc
                    }
                    val parsed = sdf.parse(cleaned) ?: continue
                    val cal = Calendar.getInstance(utc).apply { time = parsed }
                    val year = cal.get(Calendar.YEAR)
                    if (year !in 2015..2035) continue
                    val epochDay = epochDayFromYmd(
                        year = year,
                        monthZeroBased = cal.get(Calendar.MONTH),
                        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
                    )
                    val displayFmt = SimpleDateFormat("d MMM, yyyy", Locale.ENGLISH).apply {
                        timeZone = utc
                    }
                    return epochDay to displayFmt.format(parsed)
                } catch (_: Throwable) {
                }
            }
            return null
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

        private data class RawBeebomEntry(
            val name: String,
            val slug: String,
            val marketStatus: String,
            val tag: String,
            val launchDateRaw: String,
            val country: String,
            val imageUrl: String,
            val cardText: String,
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

        private fun astroImageUrl(obj: JSONObject): String {
            val titleImgObj = astroVal(obj, "titleImage") as? JSONObject
            val fromTitleImg = titleImgObj?.let { astroStr(it, "url") }.orEmpty()
            if (fromTitleImg.isNotBlank()) return normalizeBeebomImageUrl(fromTitleImg)

            val imagesList = astroVal(obj, "images") as? JSONArray
            if (imagesList != null) {
                for (i in 0 until imagesList.length()) {
                    val elem = imagesList.opt(i)
                    val imgObj = when {
                        elem is JSONArray && elem.length() >= 2 -> elem.optJSONObject(1)
                        elem is JSONObject -> elem
                        else -> null
                    }
                    val url = imgObj?.let { astroStr(it, "url") }.orEmpty()
                    val norm = normalizeBeebomImageUrl(url)
                    if (norm.isNotBlank()) return norm
                }
            }
            return ""
        }

        private fun extractFromAstroIslands(doc: org.jsoup.nodes.Document): List<RawBeebomEntry> {
            val islands = doc.select("astro-island[props*=initialMobiles]")
            if (islands.isEmpty()) return emptyList()
            val out = ArrayList<RawBeebomEntry>()
            for (island in islands) {
                val propsRaw = island.attr("props").trim()
                if (propsRaw.isBlank()) continue
                val propsObj = try {
                    JSONObject(propsRaw)
                } catch (_: Throwable) {
                    continue
                }
                val initArr = astroVal(propsObj, "initialMobiles") as? JSONArray ?: continue
                for (k in 0 until initArr.length()) {
                    val rawElem = initArr.opt(k)
                    val itemObj = when {
                        rawElem is JSONArray && rawElem.length() >= 2 -> rawElem.optJSONObject(1)
                        rawElem is JSONObject -> rawElem
                        else -> null
                    } ?: continue
                    val name = astroStr(itemObj, "name")
                    if (name.isBlank()) continue
                    out.add(
                        RawBeebomEntry(
                            name = name,
                            slug = astroStr(itemObj, "slug"),
                            marketStatus = astroStr(itemObj, "marketStatus"),
                            tag = astroStr(itemObj, "tag"),
                            launchDateRaw = astroStr(itemObj, "launchDate"),
                            country = astroStr(itemObj, "launchCountry"),
                            imageUrl = astroImageUrl(itemObj),
                            cardText = "",
                            index = out.size
                        )
                    )
                }
            }
            return out
        }

        private fun extractFromDomCards(doc: org.jsoup.nodes.Document): List<RawBeebomEntry> {
            val cards = doc.select("div.mobile-item")
            if (cards.isEmpty()) return emptyList()
            val out = ArrayList<RawBeebomEntry>(cards.size)
            cards.forEachIndexed { idx, card ->
                val titleEl = card.selectFirst("h3 a, a[class*=titleText], [class*=titleRow] a, h2, h3")
                val name = titleEl?.text()?.replace(MULTI_SPACE_REGEX, " ")?.trim().orEmpty()
                if (name.isBlank()) return@forEachIndexed

                val href = titleEl?.attr("href").orEmpty()
                    .ifBlank { card.selectFirst("a[href*=/mobile/], a[href*=/tablet/]")?.attr("href").orEmpty() }

                val rawStatusText = card.selectFirst("[class*=marketStatus]")?.text().orEmpty()
                val statusClean = rawStatusText
                    .replace(Regex("""(?i)market\s*status\s*:"""), "")
                    .replace(MULTI_SPACE_REGEX, " ")
                    .trim()

                val tagText = card.selectFirst("[class*=tag]")?.text()?.trim().orEmpty()

                val imageWrap = card.selectFirst("[class*=imageWrap]") ?: card
                val imgEl = imageWrap.selectFirst("img")
                var imgUrl = normalizeBeebomImageUrl(
                    imgEl?.absUrl("src")?.ifBlank { imgEl.attr("src") }
                        ?.ifBlank { imgEl.absUrl("data-src") }
                        ?.ifBlank { imgEl.attr("data-src") }
                        .orEmpty()
                )
                if (imgUrl.isBlank()) {
                    val srcset = imageWrap.selectFirst("source[srcset]")?.attr("srcset").orEmpty()
                    val firstSrc = srcset.substringBefore(',').trim().substringBefore(' ').trim()
                    imgUrl = normalizeBeebomImageUrl(firstSrc)
                }

                val cardText = card.text()
                val dateMatch = LAUNCHED_ON_DOM_REGEX.find(cardText)?.groupValues?.getOrNull(1)
                    ?: GENERIC_DATE_TEXT_REGEX.find(cardText)?.groupValues?.getOrNull(1)
                    ?: ""

                out.add(
                    RawBeebomEntry(
                        name = name,
                        slug = href,
                        marketStatus = statusClean,
                        tag = tagText,
                        launchDateRaw = dateMatch,
                        country = "",
                        imageUrl = imgUrl,
                        cardText = cardText,
                        index = idx
                    )
                )
            }
            return out
        }

        internal fun parseLatestLaunchesFromHtml(
            html: String,
            todayIndiaEpochDay: Long = currentIndiaEpochDay()
        ): ParseOutcome {
            val doc = Jsoup.parse(html, SOURCE_URL)
            val astroEntries = extractFromAstroIslands(doc)
            val domEntries = extractFromDomCards(doc)
            val rawEntries = astroEntries.ifEmpty { domEntries }

            if (rawEntries.isEmpty()) {
                return ParseOutcome.StructureChanged(
                    "No mobile entries found on Beebom (checked astro-island[props*=initialMobiles] and div.mobile-item)"
                )
            }

            // Build quick image fallback map from DOM/Astro if either lacks image
            val imageByKey = HashMap<String, String>()
            for (e in domEntries + astroEntries) {
                if (e.imageUrl.isNotBlank()) {
                    imageByKey.putIfAbsent(canonicalModelKey(stripVariantSuffixes(e.name)), e.imageUrl)
                }
            }

            data class Candidate(
                val cleanName: String,
                val hadVariantSuffix: Boolean,
                val launchDateDisplay: String,
                val launchDateEpochDay: Long,
                val imageUrl: String,
                val originalIndex: Int
            )

            var itemsWithAnyDate = 0
            val byModelKey = LinkedHashMap<String, Candidate>()

            for (entry in rawEntries) {
                val rawTitle = entry.name.trim()
                if (rawTitle.isBlank()) continue

                if (entry.slug.contains("/tablet", ignoreCase = true) ||
                    TABLET_TITLE_REGEX.containsMatchIn(rawTitle)
                ) {
                    continue
                }

                if (entry.country.isNotBlank() && !entry.country.contains("india", ignoreCase = true)) {
                    continue
                }

                val statusAndTag = "${entry.marketStatus} ${entry.tag} ${entry.cardText}".trim()
                if (UPCOMING_OR_RUMOURED_REGEX.containsMatchIn(entry.marketStatus) ||
                    UPCOMING_OR_RUMOURED_REGEX.containsMatchIn(entry.tag) ||
                    UPCOMING_OR_RUMOURED_REGEX.containsMatchIn(rawTitle)
                ) {
                    continue
                }

                val statusAccepted = entry.marketStatus.isBlank() ||
                    LAUNCHED_OR_IN_STOCK_STATUS_REGEX.containsMatchIn(entry.marketStatus) ||
                    entry.cardText.contains("Launched on:", ignoreCase = true)
                if (!statusAccepted) continue

                val parsedDate = parseReleaseDate(entry.launchDateRaw)
                    ?: continue

                itemsWithAnyDate++
                val (epochDay, displayDate) = parsedDate

                // Only phones dated today or earlier
                if (epochDay > todayIndiaEpochDay) continue

                val cleanName = stripVariantSuffixes(rawTitle)
                if (cleanName.length < 2) continue
                val hadVariantSuffix = !cleanName.equals(rawTitle, ignoreCase = true)
                val modelKey = canonicalModelKey(cleanName)
                if (modelKey.isEmpty()) continue

                val resolvedImg = entry.imageUrl.ifBlank { imageByKey[modelKey].orEmpty() }

                val candidate = Candidate(
                    cleanName = cleanName,
                    hadVariantSuffix = hadVariantSuffix,
                    launchDateDisplay = displayDate,
                    launchDateEpochDay = epochDay,
                    imageUrl = resolvedImg,
                    originalIndex = entry.index
                )

                val existing = byModelKey[modelKey]
                if (existing == null) {
                    byModelKey[modelKey] = candidate
                } else {
                    val preferredName = when {
                        existing.hadVariantSuffix && !candidate.hadVariantSuffix -> candidate.cleanName
                        !existing.hadVariantSuffix && candidate.hadVariantSuffix -> existing.cleanName
                        else -> existing.cleanName
                    }
                    val earliestEpoch = minOf(existing.launchDateEpochDay, candidate.launchDateEpochDay)
                    val earliestDisplay = if (existing.launchDateEpochDay <= candidate.launchDateEpochDay) {
                        existing.launchDateDisplay
                    } else {
                        candidate.launchDateDisplay
                    }
                    byModelKey[modelKey] = existing.copy(
                        cleanName = preferredName,
                        hadVariantSuffix = existing.hadVariantSuffix && candidate.hadVariantSuffix,
                        launchDateEpochDay = earliestEpoch,
                        launchDateDisplay = earliestDisplay,
                        imageUrl = existing.imageUrl.ifBlank { candidate.imageUrl },
                        originalIndex = minOf(existing.originalIndex, candidate.originalIndex)
                    )
                }
            }

            if (itemsWithAnyDate == 0) {
                return ParseOutcome.MissingDates("Found ${rawEntries.size} items on Beebom, but none had a readable launch date")
            }

            val sortedTop10 = byModelKey.values
                .sortedWith(
                    compareByDescending<Candidate> { it.launchDateEpochDay }
                        .thenBy { it.originalIndex }
                )
                .take(MAX_LATEST_LAUNCHES)
                .map {
                    LatestLaunchPhone(
                        modelName = it.cleanName,
                        launchDateDisplay = it.launchDateDisplay,
                        launchDateEpochDay = it.launchDateEpochDay,
                        imageUrl = it.imageUrl
                    )
                }

            return if (sortedTop10.isEmpty()) {
                ParseOutcome.Empty("No already-launched phones remained after filtering upcoming/rumoured/tablets")
            } else {
                ParseOutcome.Success(sortedTop10)
            }
        }

        private fun epochDayFromYmd(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
            val utc = TimeZone.getTimeZone("UTC")
            val cal = Calendar.getInstance(utc).apply {
                clear()
                set(year, monthZeroBased, dayOfMonth, 0, 0, 0)
            }
            return cal.timeInMillis / 86_400_000L
        }
    }
}
