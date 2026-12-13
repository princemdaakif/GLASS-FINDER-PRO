package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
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
    val launchDateEpochDay: Long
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
    data class Failed(val reason: String) : LatestLaunchesFetchResult()
}

/**
 * Fetches and caches the top 5 newest phones launched in India from MySmartPrice
 * (`https://www.mysmartprice.com/mobile/pricelist/latest-mobile-phones.html`) using OkHttp + Jsoup.
 *
 * Rules enforced:
 * - Zero API keys, tokens, AI, or hardcoded/invented model names.
 * - Uses verified live selectors (`div.spec_card`, `div.lst_card h2`, `div.r_date span.date`).
 * - Excludes upcoming, rumoured, expected, future-dated entries, and tablets.
 * - Strips RAM/storage variant suffixes and keeps strictly one entry per model.
 * - Sorts strictly newest-first by parsed launch date (fails cleanly if page has no dates).
 * - Never bypasses blocks/captchas; detects and reports blocked responses honestly.
 * - Saves the 5 models locally on device for instant display; keeps last saved list on failure.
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

    fun hasSavedLaunches(): Boolean = _snapshot.value.phones.isNotEmpty()

    /**
     * Refreshes the Latest Launches list if no list is saved or if the last fetch was at least
     * [maxAgeMs] ago (default: 24 hours). On any failure, preserves the previously saved list.
     */
    suspend fun refreshIfStale(
        force: Boolean = false,
        maxAgeMs: Long = ONE_DAY_MS
    ): LatestLaunchesFetchResult = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val current = _snapshot.value
            val now = clock()
            if (!force && current.phones.isNotEmpty() && current.fetchedAtMs > 0L && (now - current.fetchedAtMs) < maxAgeMs) {
                return@withLock LatestLaunchesFetchResult.Success(current)
            }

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
                    safeLogW("MySmartPrice blocked request (NOT bypassed): HTTP ${fetchOutcome.httpStatus} - ${fetchOutcome.reason}")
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
                            safeLogI("Saved ${updated.phones.size} latest launches: ${updated.phones.joinToString { "${it.modelName} (${it.launchDateDisplay})" }}")
                            LatestLaunchesFetchResult.Success(updated)
                        }
                        is ParseOutcome.MissingDates -> {
                            safeLogW("Latest launches page had no parseable launch dates: ${parsed.reason}")
                            LatestLaunchesFetchResult.MissingDates(parsed.reason)
                        }
                        is ParseOutcome.Empty -> {
                            safeLogW("Latest launches parse returned empty list (keeping saved list): ${parsed.reason}")
                            LatestLaunchesFetchResult.Failed(parsed.reason)
                        }
                    }
                }
            }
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
                if (name.isNotEmpty() && dateDisp.isNotEmpty() && epochDay != Long.MIN_VALUE) {
                    phones.add(
                        LatestLaunchPhone(
                            modelName = name,
                            launchDateDisplay = dateDisp,
                            launchDateEpochDay = epochDay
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
        data class Empty(val reason: String) : ParseOutcome()
    }

    companion object {
        const val SOURCE_URL = "https://www.mysmartprice.com/mobile/pricelist/latest-mobile-phones.html"
        const val MAX_LATEST_LAUNCHES = 5
        const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
        private const val PREFS_NAME = "glass_finder_latest_launches_v1"
        private const val KEY_SNAPSHOT_JSON = "latest_launches_snapshot"

        private const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val TABLET_TITLE_REGEX = Regex(
            """(?i)\b(?:tab|tablet|ipad|pad)\b"""
        )
        private val SCREEN_INCHES_REGEX = Regex(
            """(\d+(?:\.\d+)?)\s*(?:″|"|inch|inches)"""
        )
        private val FOLDABLE_REGEX = Regex(
            """(?i)\b(?:fold|trifold|flip)\b"""
        )
        private val UPCOMING_OR_RUMOURED_REGEX = Regex(
            """(?i)\b(?:upcoming|rumou?red|expected|not\s+released|unofficial|coming\s+soon|to\s+be\s+launched|leaked)\b"""
        )
        private val BLOCKED_HTML_REGEX = Regex(
            """(?i)(?:just a moment\.\.\.|cf-browser-verification|challenges\.cloudflare\.com|access denied|attention required!|verify you are human|captcha)"""
        )

        // Variant suffix patterns: RAM/storage variants like "6GB RAM", "128GB", "512GB", "1TB",
        // "(8GB RAM + 256GB)", "8GB/256GB", "6GB 128GB", "12GB RAM 512GB"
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
                // Retry transient IO/5xx errors with fresh connections, but DO NOT retry 403/429 blocks
                var blockedOutcome: HtmlFetchOutcome.Blocked? = null
                val result = NetworkHelper.executeWithRetry(
                    client = client,
                    request = req
                ) { resp ->
                    val status = resp.code
                    val html = resp.body?.string().orEmpty()
                    if (status == 401 || status == 403 || status == 429) {
                        blockedOutcome = HtmlFetchOutcome.Blocked(status, "HTTP $status from MySmartPrice")
                        return@executeWithRetry blockedOutcome!!
                    }
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP $status from MySmartPrice")
                    }
                    if (isBlockedHtml(html)) {
                        blockedOutcome = HtmlFetchOutcome.Blocked(status, "Anti-bot / challenge page detected")
                        return@executeWithRetry blockedOutcome!!
                    }
                    if (html.isBlank()) {
                        throw IOException("Empty HTML body from MySmartPrice")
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
            val head = html.take(4000)
            return BLOCKED_HTML_REGEX.containsMatchIn(head) && !html.contains("spec_card")
        }

        /**
         * Strips RAM/storage variant suffixes (e.g. `"6GB RAM"`, `"128GB"`, `"512GB"`, `"(8GB/256GB)"`)
         * so every phone appears as one clean model entry rather than per-variant duplicates.
         */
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
            val cleaned = rawDateText
                .replace('\u00A0', ' ')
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

        internal fun parseLatestLaunchesFromHtml(
            html: String,
            todayIndiaEpochDay: Long = currentIndiaEpochDay()
        ): ParseOutcome {
            val doc = Jsoup.parse(html, SOURCE_URL)
            val cards = doc.select("div.spec_card")
            if (cards.isEmpty()) {
                return ParseOutcome.Empty("No div.spec_card items found on MySmartPrice page")
            }

            data class Candidate(
                val cleanName: String,
                val hadVariantSuffix: Boolean,
                val launchDateDisplay: String,
                val launchDateEpochDay: Long,
                val originalIndex: Int
            )

            var cardsWithAnyDate = 0
            val byModelKey = LinkedHashMap<String, Candidate>()

            cards.forEachIndexed { idx, card ->
                val lstCard = card.selectFirst("div.lst_card") ?: card
                val nameLink = lstCard.selectFirst("a[href*=-msp]")
                val rawTitle = lstCard.selectFirst("h2")?.text()?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: nameLink?.text()?.trim().orEmpty()
                if (rawTitle.isBlank()) return@forEachIndexed

                val href = nameLink?.attr("abs:href").orEmpty()
                if (href.contains("/tablet/", ignoreCase = true) ||
                    href.contains("/tablets/", ignoreCase = true)
                ) {
                    return@forEachIndexed
                }

                // Exclude tablets by title or display size >= 8.0" (unless foldable phone)
                if (TABLET_TITLE_REGEX.containsMatchIn(rawTitle)) return@forEachIndexed
                val displaySpec = card.selectFirst("li.spcfctns__item--dsply")?.text().orEmpty()
                if (!FOLDABLE_REGEX.containsMatchIn(rawTitle)) {
                    val inches = SCREEN_INCHES_REGEX.find(displaySpec)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                    if (inches != null && inches >= 8.0) return@forEachIndexed
                }

                // Exclude upcoming / rumoured / expected entries
                val dateContainerText = lstCard.selectFirst("div.r_date")?.text().orEmpty()
                val statusBadgeText = lstCard.selectFirst("span.store_status")?.text().orEmpty()
                val headerText = "$dateContainerText $statusBadgeText"
                if (UPCOMING_OR_RUMOURED_REGEX.containsMatchIn(headerText) ||
                    UPCOMING_OR_RUMOURED_REGEX.containsMatchIn(rawTitle)
                ) {
                    return@forEachIndexed
                }

                val rawDateSpan = lstCard.selectFirst("div.r_date span.date")?.text()?.trim().orEmpty()
                val parsedDate = parseReleaseDate(rawDateSpan.ifBlank { dateContainerText })
                    ?: return@forEachIndexed

                cardsWithAnyDate++
                val (epochDay, displayDate) = parsedDate

                // Only phones ALREADY launched in India (never future dates)
                if (epochDay > todayIndiaEpochDay) return@forEachIndexed

                val cleanName = stripVariantSuffixes(rawTitle)
                if (cleanName.length < 2) return@forEachIndexed
                val hadVariantSuffix = !cleanName.equals(rawTitle.trim(), ignoreCase = true)
                val modelKey = canonicalModelKey(cleanName)
                if (modelKey.isEmpty()) return@forEachIndexed

                val candidate = Candidate(
                    cleanName = cleanName,
                    hadVariantSuffix = hadVariantSuffix,
                    launchDateDisplay = displayDate,
                    launchDateEpochDay = epochDay,
                    originalIndex = idx
                )

                val existing = byModelKey[modelKey]
                if (existing == null) {
                    byModelKey[modelKey] = candidate
                } else {
                    // Deduplicate RAM/storage variants of the same phone into one entry.
                    // Prefer the base (non-variant) entry and its original launch date so a later
                    // storage SKU (e.g. "512GB" added days later) doesn't falsely re-launch an older phone.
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
                        originalIndex = minOf(existing.originalIndex, candidate.originalIndex)
                    )
                }
            }

            if (cardsWithAnyDate == 0) {
                return ParseOutcome.MissingDates("Found ${cards.size} cards on MySmartPrice, but none contained a parseable launch date")
            }

            val sortedTop5 = byModelKey.values
                .sortedWith(
                    compareByDescending<Candidate> { it.launchDateEpochDay }
                        .thenBy { it.originalIndex }
                )
                .take(MAX_LATEST_LAUNCHES)
                .map {
                    LatestLaunchPhone(
                        modelName = it.cleanName,
                        launchDateDisplay = it.launchDateDisplay,
                        launchDateEpochDay = it.launchDateEpochDay
                    )
                }

            return if (sortedTop5.isEmpty()) {
                ParseOutcome.Empty("No already-launched Indian phones remained after filtering upcoming/rumoured/tablets")
            } else {
                ParseOutcome.Success(sortedTop5)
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
