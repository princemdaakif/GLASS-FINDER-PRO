package com.glassfinderpro.aakif

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class FallbackStepType {
    EXACT_NORMALIZED,
    STRIP_SUFFIXES,
    SPACING_VARIANT,
    DROP_BRAND_PREFIX,
    BASE_MODEL_TRIM,
    DEVICE_ALIAS,
    OFFLINE_FUZZY
}

@Immutable
data class QueryCandidate(
    val query: String,
    val step: FallbackStepType,
    val reason: String,
    val isLastResortTrim: Boolean = false
)

@Immutable
data class SearchResolutionInfo(
    val originalQuery: String,
    val matchedQuery: String,
    val fallbackReason: String?,
    val triedQueries: List<String> = emptyList(),
    val aliasSuggestions: List<String> = emptyList(),
    val isLastResortTrim: Boolean = false
)

@Immutable
data class SearchResolutionResult<T>(
    val items: List<T>,
    val originalQuery: String,
    val matchedQuery: String,
    val fallbackReason: String?,
    val triedQueries: List<String>,
    val aliasSuggestions: List<String>,
    val isLastResortTrim: Boolean = false
) {
    fun toInfo(): SearchResolutionInfo = SearchResolutionInfo(
        originalQuery = originalQuery,
        matchedQuery = matchedQuery,
        fallbackReason = fallbackReason,
        triedQueries = triedQueries,
        aliasSuggestions = aliasSuggestions,
        isLastResortTrim = isLastResortTrim
    )
}

/**
 * Shared smart multi-fallback query builder + Indian/Global twin-phone alias resolver
 * used by Meibo (WeilitelRepository), NE-Minute (NEMinuteScraper), and VoiceSearchHelper.
 */
object SmartQueryEngine {

    // Optional zero-key public alias JSON hosted on GitHub (gracefully skipped if offline or missing)
    private const val PUBLIC_ALIAS_URL =
        "https://raw.githubusercontent.com/${AppUpdateManager.GITHUB_OWNER}/${AppUpdateManager.GITHUB_REPO}/main/app/src/main/assets/model_aliases.json"
    private const val BUNDLED_ALIAS_ASSET = "model_aliases.json"
    private const val PUBLIC_ALIAS_CACHE_FILE = "public_model_aliases_v1.json"
    private val PUBLIC_ALIAS_TTL_MS = TimeUnit.DAYS.toMillis(7)

    // Pre-compiled Regex instances (never allocate inside loops or composables)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val SPECIAL_CHARS_REGEX = Regex("""[^a-zA-Z0-9+\-\s]""")
    private val SUFFIX_TOKENS_REGEX = Regex(
        """(?i)\b(5g|4g|lte|nfc|uw|global|india|indian|edition|dual\s+sim|dual|sim|2023|2024|2025|2026)\b"""
    )
    private val FILLER_WORDS_REGEX = Regex(
        """(?i)\b(tempered|glass|screen|guard|protector|mobile|phone|cover|case|uv|5d|9d|11d)\b"""
    )
    private val LETTER_SPACE_DIGIT_REGEX = Regex("""(?i)\b([a-z]+)\s+(\d+[a-z]*)\b""")
    private val ALPHANUM_SPACE_TIER_REGEX = Regex(
        """(?i)\b([a-z]*\d+[a-z]*)\s+(pro\s*max|pro\+|pro\s*plus|pro|ultra|plus|max|lite|neo|mini|fe|se|air|gt|turbo|prime|play|power|youth|ace|edge|note)\b"""
    )
    private val MERGED_TIER_REGEX = Regex(
        """(?i)\b([a-z]+\d+)(pro\s*max|pro\+|pro|ultra|plus|max|lite|neo|mini|fe|se|gt|turbo|elite)\b"""
    )
    private val TRAILING_LETTER_MERGED_REGEX = Regex("""(?i)\b([a-z]+\d+)([exsic])\b""")
    private val TRAILING_LETTER_SPACED_REGEX = Regex("""(?i)\b([a-z]+\d+)\s+([exsic])\b""")
    private val TRAILING_MODIFIER_REGEX = Regex(
        """(?i)\s+\b(pro\s*max|pro\s*plus|pro\+|ultra|plus|lite|neo|fe|se|pro|e|s|c|i)\b$"""
    )

    private val BRAND_PREFIXES = listOf(
        "samsung galaxy", "xiaomi redmi",
        "vivo", "iqoo", "oppo", "realme", "redmi", "xiaomi", "mi", "poco",
        "samsung", "galaxy", "oneplus", "motorola", "moto", "nothing", "cmf",
        "infinix", "tecno", "itel", "apple", "iphone", "google", "pixel",
        "honor", "huawei", "nokia", "lava", "asus", "sony"
    ).sortedByDescending { it.length }

    private val BRAND_SINGLE_TOKENS = setOf(
        "vivo", "iqoo", "oppo", "realme", "redmi", "xiaomi", "mi", "poco",
        "samsung", "galaxy", "oneplus", "motorola", "moto", "nothing", "cmf",
        "infinix", "tecno", "itel", "apple", "iphone", "google", "pixel",
        "honor", "huawei", "nokia", "lava", "asus", "sony"
    )

    // Built-in offline Indian & Global rebrand/twin-screen phone aliases (identical display fit)
    private val builtInAliasGroups: List<List<String>> = listOf(
        listOf("vivo t2 pro", "iqoo z7 pro", "vivo s17e"),
        listOf("vivo t3", "iqoo z9"),
        listOf("vivo t3x", "iqoo z9x"),
        listOf("vivo t3 lite", "iqoo z9 lite"),
        listOf("vivo t3 pro", "iqoo z9s pro"),
        listOf("vivo t2", "iqoo z7"),
        listOf("vivo t2x", "iqoo z7x"),
        listOf("vivo t1", "iqoo z6", "vivo t1 44w"),
        listOf("vivo y200e", "vivo y100 4g"),
        listOf("vivo v30", "vivo s18"),
        listOf("vivo v30 pro", "vivo s18 pro"),
        listOf("vivo v29", "vivo s17"),
        listOf("vivo v27", "vivo s16"),
        listOf("redmi note 13", "poco x6 neo", "redmi note 13r pro"),
        listOf("redmi note 13 pro", "poco x6"),
        listOf("redmi note 12", "poco x5"),
        listOf("redmi note 12 pro", "poco x5 pro"),
        listOf("redmi note 12 turbo", "poco f5"),
        listOf("redmi turbo 3", "poco f6"),
        listOf("redmi 12", "poco m6 pro"),
        listOf("redmi 13", "poco m6"),
        listOf("redmi 13c", "poco c65"),
        listOf("redmi 12c", "poco c55"),
        listOf("redmi a3", "poco c61"),
        listOf("redmi k50i", "poco x4 gt"),
        listOf("redmi note 11", "poco m4 pro"),
        listOf("redmi note 11s", "poco m4 pro 4g"),
        listOf("realme narzo 60", "realme 11"),
        listOf("realme narzo 60x", "realme 11x"),
        listOf("realme narzo 60 pro", "realme 11 pro"),
        listOf("realme narzo 70", "realme p1"),
        listOf("realme narzo 70 pro", "realme 12+"),
        listOf("realme narzo 70x", "realme 12x"),
        listOf("realme narzo n55", "realme c55"),
        listOf("realme narzo n53", "realme c53"),
        listOf("realme narzo 50", "realme 8i"),
        listOf("realme p1 pro", "realme 12 pro"),
        listOf("oneplus nord ce 4", "oppo k12"),
        listOf("oneplus nord ce 4 lite", "oppo k12x"),
        listOf("oneplus nord ce 3 lite", "realme 11 pro"),
        listOf("oneplus nord 3", "oneplus ace 2v"),
        listOf("oneplus 11r", "oneplus ace 2"),
        listOf("oneplus 12r", "oneplus ace 3"),
        listOf("moto g54", "moto g64"),
        listOf("galaxy a54", "galaxy f54", "galaxy m54"),
        listOf("galaxy a34", "galaxy m34", "galaxy f34"),
        listOf("galaxy a15", "galaxy f15", "galaxy m15"),
        listOf("infinix note 40", "infinix note 40 pro"),
        listOf("tecno pova 6 pro", "tecno camon 30")
    )

    private val dynamicAliasMap = ConcurrentHashMap<String, List<String>>()
    private val hasAttemptedPublicAliasWarmup = AtomicBoolean(false)

    // Bounded cache for instant repeat resolutions (key = "scope|normalizedOriginal" -> resolved query)
    private data class CachedResolution(
        val matchedQuery: String,
        val fallbackReason: String?,
        val aliasSuggestions: List<String>,
        val isLastResortTrim: Boolean
    )

    private val resolvedQueryCache = object : LruCache<String, CachedResolution>(128) {}

    init {
        registerAliasGroups(builtInAliasGroups)
    }

    private fun registerAliasGroups(groups: List<List<String>>) {
        for (group in groups) {
            val cleanedGroup = group.map { normalizeBasic(it) }.filter { it.isNotEmpty() }.distinct()
            if (cleanedGroup.size < 2) continue
            for (model in cleanedGroup) {
                val key = normalizeAlphanumeric(model)
                if (key.isEmpty()) continue
                val existing = dynamicAliasMap[key].orEmpty()
                val merged = (existing + cleanedGroup.filter { normalizeAlphanumeric(it) != key }).distinct()
                dynamicAliasMap[key] = merged
            }
        }
    }

    /**
     * Returns a non-blocking snapshot of all known phone model names from built-in and loaded
     * model_aliases.json groups for fast N-best voice hypothesis scoring.
     */
    fun getKnownAliasModelsSnapshot(): Set<String> {
        val out = LinkedHashSet<String>()
        for (group in builtInAliasGroups) {
            out.addAll(group)
        }
        for (aliases in dynamicAliasMap.values) {
            out.addAll(aliases)
        }
        return out
    }

    fun normalizeAlphanumeric(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch.isLetterOrDigit()) {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    fun normalizeBasic(input: String): String {
        if (input.isBlank()) return ""
        val cleaned = SPECIAL_CHARS_REGEX.replace(input, " ")
        return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
    }

    fun stripFillerWords(input: String): String {
        val noFillers = FILLER_WORDS_REGEX.replace(input, " ")
        return MULTI_SPACE_REGEX.replace(noFillers, " ").trim()
    }

    fun stripNetworkAndEditionSuffixes(input: String): String {
        val stripped = SUFFIX_TOKENS_REGEX.replace(input, " ")
        return MULTI_SPACE_REGEX.replace(stripped, " ").trim()
    }

    fun dropLeadingBrand(input: String): String {
        val lower = input.trim().lowercase(Locale.ROOT)
        for (brand in BRAND_PREFIXES) {
            if (lower.startsWith("$brand ")) {
                val remainder = input.trim().substring(brand.length).trim()
                if (remainder.length >= 2) return remainder
            }
        }
        // Single token brand fallback
        val firstSpace = lower.indexOf(' ')
        if (firstSpace > 0) {
            val firstWord = lower.substring(0, firstSpace)
            if (firstWord in BRAND_SINGLE_TOKENS) {
                val remainder = input.trim().substring(firstSpace + 1).trim()
                if (remainder.length >= 2) return remainder
            }
        }
        return input.trim()
    }

    /**
     * Generates spacing & hyphen toggle variants:
     * "t2 pro" <-> "t2pro", "v30e" <-> "v30 e", "note 13" <-> "note13", "v70elite" <-> "v70 elite"
     */
    fun generateSpacingVariants(input: String): List<String> {
        val out = LinkedHashSet<String>()
        val base = normalizeBasic(input)
        if (base.isEmpty()) return emptyList()

        // Replace hyphen with space and vice-versa
        if (base.contains('-')) {
            out.add(MULTI_SPACE_REGEX.replace(base.replace('-', ' '), " ").trim())
        }

        // "t2 pro" -> "t2pro", "s24 ultra" -> "s24ultra"
        val mergedTier = ALPHANUM_SPACE_TIER_REGEX.replace(base) { m ->
            "${m.groupValues[1]}${m.groupValues[2].replace(" ", "")}"
        }
        if (!mergedTier.equals(base, ignoreCase = true)) {
            out.add(mergedTier)
        }

        // "v70elite" -> "v70 elite", "t2pro" -> "t2 pro"
        val splitTier = MERGED_TIER_REGEX.replace(base) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        if (!splitTier.equals(base, ignoreCase = true)) {
            out.add(splitTier)
        }

        // "v30e" -> "v30 e"
        val splitLetter = TRAILING_LETTER_MERGED_REGEX.replace(base) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        if (!splitLetter.equals(base, ignoreCase = true)) {
            out.add(splitLetter)
        }

        // "v30 e" -> "v30e"
        val mergedLetter = TRAILING_LETTER_SPACED_REGEX.replace(base) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}"
        }
        if (!mergedLetter.equals(base, ignoreCase = true)) {
            out.add(mergedLetter)
        }

        // "note 13" -> "note13"
        val mergedDigit = LETTER_SPACE_DIGIT_REGEX.replace(base) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}"
        }
        if (!mergedDigit.equals(base, ignoreCase = true)) {
            out.add(mergedDigit)
        }

        out.remove(base)
        return out.filter { it.length >= 2 }
    }

    /**
     * Looks up known identical-screen twin phones for any query (brand included or stripped).
     */
    fun getAliasSuggestions(rawQuery: String): List<String> {
        val normalized = normalizeBasic(rawQuery)
        if (normalized.isEmpty()) return emptyList()
        val stripped = stripNetworkAndEditionSuffixes(stripFillerWords(normalized))
        val candidatesToCheck = listOf(normalized, stripped, dropLeadingBrand(stripped))

        val result = LinkedHashSet<String>()
        for (cand in candidatesToCheck) {
            val key = normalizeAlphanumeric(cand)
            if (key.isEmpty()) continue
            dynamicAliasMap[key]?.forEach { alias ->
                if (normalizeAlphanumeric(alias) != key) {
                    result.add(formatDisplayModel(alias))
                }
            }
            // Partial key lookup if user typed brand + model without space or vice versa
            for ((mapKey, aliases) in dynamicAliasMap) {
                if (mapKey == key || (key.length >= 4 && mapKey.endsWith(key))) {
                    aliases.forEach { alias ->
                        if (normalizeAlphanumeric(alias) != key) {
                            result.add(formatDisplayModel(alias))
                        }
                    }
                }
            }
        }
        return result.take(5)
    }

    private fun formatDisplayModel(raw: String): String {
        return raw.split(" ").joinToString(" ") { word ->
            when (word.lowercase(Locale.ROOT)) {
                "iqoo" -> "iQOO"
                "iphone" -> "iPhone"
                "oneplus" -> "OnePlus"
                "cmf" -> "CMF"
                "fe", "se", "gt", "ce" -> word.uppercase(Locale.ROOT)
                else -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }
        }
    }

    /**
     * Generates the ordered progressive fallback candidate list for a user query.
     */
    fun buildFallbackCandidates(rawQuery: String): List<QueryCandidate> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return emptyList()

        val candidates = ArrayList<QueryCandidate>(16)
        val seenKeys = HashSet<String>()

        fun addCandidate(query: String, step: FallbackStepType, reason: String, isLastResort: Boolean = false) {
            val q = MULTI_SPACE_REGEX.replace(query.trim(), " ")
            if (q.length < 2) return
            val key = q.lowercase(Locale.ROOT)
            if (seenKeys.add(key)) {
                candidates.add(QueryCandidate(q, step, reason, isLastResort))
            }
        }

        // Step 1: Exact normalized (clean special chars + filler words)
        addCandidate(trimmed, FallbackStepType.EXACT_NORMALIZED, "exact match")
        val basic = normalizeBasic(trimmed)
        val noFillers = stripFillerWords(basic)
        if (noFillers != trimmed && noFillers.isNotEmpty()) {
            addCandidate(noFillers, FallbackStepType.EXACT_NORMALIZED, "cleaned query")
        }

        // Step 2: Strip network & edition suffixes (5G, 4G, LTE, India, 2024...)
        val baseForSuffix = if (noFillers.isNotEmpty()) noFillers else basic
        val withoutSuffix = stripNetworkAndEditionSuffixes(baseForSuffix)
        if (!withoutSuffix.equals(baseForSuffix, ignoreCase = true) && withoutSuffix.length >= 2) {
            val removedTokens = findRemovedTokens(baseForSuffix, withoutSuffix)
            val reasonText = if (removedTokens.isNotEmpty()) {
                "removed ${removedTokens.joinToString(" ") { "\"${it.uppercase(Locale.ROOT)}\"" }}"
            } else {
                "stripped edition suffix"
            }
            addCandidate(withoutSuffix, FallbackStepType.STRIP_SUFFIXES, reasonText)
        }

        val primaryCore = if (withoutSuffix.length >= 2) withoutSuffix else baseForSuffix

        // Step 3: Spacing & hyphen variants on primaryCore
        generateSpacingVariants(primaryCore).forEach { variant ->
            addCandidate(variant, FallbackStepType.SPACING_VARIANT, "spacing match \"$variant\"")
        }

        // Step 4: Drop leading brand prefix ("vivo t2 pro" -> "t2 pro", "t2pro")
        val withoutBrand = dropLeadingBrand(primaryCore)
        if (!withoutBrand.equals(primaryCore, ignoreCase = true) && withoutBrand.length >= 2) {
            addCandidate(withoutBrand, FallbackStepType.DROP_BRAND_PREFIX, "model without brand prefix")
            generateSpacingVariants(withoutBrand).forEach { variant ->
                addCandidate(variant, FallbackStepType.DROP_BRAND_PREFIX, "compact model \"$variant\"")
            }
        }

        // Step 6 (prioritized before destructive trim): Twin/Rebrand Alias lookup
        val aliases = getAliasSuggestions(primaryCore)
        aliases.forEach { alias ->
            addCandidate(alias, FallbackStepType.DEVICE_ALIAS, "twin model alias for \"$primaryCore\"")
            val aliasNoBrand = dropLeadingBrand(alias)
            if (!aliasNoBrand.equals(alias, ignoreCase = true)) {
                addCandidate(aliasNoBrand, FallbackStepType.DEVICE_ALIAS, "twin alias \"$alias\"")
            }
        }

        // Step 5 (Last Resort): Progressively drop trailing tier modifiers (Pro, Ultra, Lite, Neo, etc.)
        var trimmedModel = primaryCore
        var steps = 0
        while (steps < 2) {
            val match = TRAILING_MODIFIER_REGEX.find(trimmedModel) ?: break
            val droppedMod = match.groupValues[1].trim()
            val candidate = TRAILING_MODIFIER_REGEX.replace(trimmedModel, "").trim()
            if (candidate.length < 2) break
            addCandidate(
                query = candidate,
                step = FallbackStepType.BASE_MODEL_TRIM,
                reason = "base model (trimmed \"$droppedMod\" — verify screen size)",
                isLastResort = true
            )
            val noBrandTrimmed = dropLeadingBrand(candidate)
            if (!noBrandTrimmed.equals(candidate, ignoreCase = true) && noBrandTrimmed.length >= 2) {
                addCandidate(
                    query = noBrandTrimmed,
                    step = FallbackStepType.BASE_MODEL_TRIM,
                    reason = "base model without brand (trimmed \"$droppedMod\" — verify fit)",
                    isLastResort = true
                )
            }
            trimmedModel = candidate
            steps++
        }

        return candidates
    }

    private fun findRemovedTokens(before: String, after: String): List<String> {
        val afterSet = after.lowercase(Locale.ROOT).split(MULTI_SPACE_REGEX).toSet()
        return before.split(MULTI_SPACE_REGEX).filter { token ->
            token.isNotBlank() && token.lowercase(Locale.ROOT) !in afterSet
        }
    }

    /**
     * Executes the multi-fallback search pipeline against any network/local fetcher.
     * Supports early exit, coroutine cancellation, and instant cached fallback mapping.
     */
    suspend fun <T> resolveSearch(
        scopeTag: String,
        originalQuery: String,
        bypassCache: Boolean = false,
        fetcher: suspend (candidateQuery: String) -> List<T>,
        offlineFuzzyFallback: suspend (cleanedQuery: String) -> List<T>
    ): SearchResolutionResult<T> {
        val raw = originalQuery.trim()
        val cacheKey = "$scopeTag|${normalizeAlphanumeric(raw)}"
        val aliasSuggestions = getAliasSuggestions(raw)

        // Fast path: if we already resolved which fallback query worked for this input, try it first
        if (!bypassCache) {
            val cachedWin = resolvedQueryCache.get(cacheKey)
            if (cachedWin != null) {
                currentCoroutineContext().ensureActive()
                val items = fetcher(cachedWin.matchedQuery)
                if (items.isNotEmpty()) {
                    return SearchResolutionResult(
                        items = items,
                        originalQuery = raw,
                        matchedQuery = cachedWin.matchedQuery,
                        fallbackReason = cachedWin.fallbackReason,
                        triedQueries = listOf(cachedWin.matchedQuery),
                        aliasSuggestions = (cachedWin.aliasSuggestions + aliasSuggestions).distinct(),
                        isLastResortTrim = cachedWin.isLastResortTrim
                    )
                }
            }
        }

        val candidates = buildFallbackCandidates(raw)
        val tried = ArrayList<String>(candidates.size)
        var lastError: Throwable? = null

        for ((index, cand) in candidates.withIndex()) {
            currentCoroutineContext().ensureActive()
            tried.add(cand.query)
            try {
                val items = fetcher(cand.query)
                if (items.isNotEmpty()) {
                    val reason = if (index == 0) null else cand.reason
                    if (index > 0) {
                        resolvedQueryCache.put(
                            cacheKey,
                            CachedResolution(
                                matchedQuery = cand.query,
                                fallbackReason = reason,
                                aliasSuggestions = aliasSuggestions,
                                isLastResortTrim = cand.isLastResortTrim
                            )
                        )
                    }
                    return SearchResolutionResult(
                        items = items,
                        originalQuery = raw,
                        matchedQuery = cand.query,
                        fallbackReason = reason,
                        triedQueries = tried,
                        aliasSuggestions = aliasSuggestions,
                        isLastResortTrim = cand.isLastResortTrim
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                // If it's clearly a network/IP block and we already failed primary, try local fuzzy immediately
                if (NetworkHelper.isNetworkOrIpIssue(t) && index == 0) {
                    val fuzzyItems = offlineFuzzyFallback(cand.query)
                    if (fuzzyItems.isNotEmpty()) {
                        return SearchResolutionResult(
                            items = fuzzyItems,
                            originalQuery = raw,
                            matchedQuery = cand.query,
                            fallbackReason = "offline cached fuzzy match (network unavailable)",
                            triedQueries = tried,
                            aliasSuggestions = aliasSuggestions,
                            isLastResortTrim = false
                        )
                    }
                    throw t
                }
            }
        }

        // Step 7: Offline cached fuzzy fallback
        val cleanedPrimary = candidates.firstOrNull()?.query ?: raw
        val fuzzyItems = offlineFuzzyFallback(cleanedPrimary)
        if (fuzzyItems.isNotEmpty()) {
            return SearchResolutionResult(
                items = fuzzyItems,
                originalQuery = raw,
                matchedQuery = cleanedPrimary,
                fallbackReason = "fuzzy match from cached catalog",
                triedQueries = tried,
                aliasSuggestions = aliasSuggestions,
                isLastResortTrim = false
            )
        }

        if (lastError != null) {
            throw lastError
        }

        return SearchResolutionResult(
            items = emptyList(),
            originalQuery = raw,
            matchedQuery = raw,
            fallbackReason = null,
            triedQueries = tried,
            aliasSuggestions = aliasSuggestions,
            isLastResortTrim = false
        )
    }

    /**
     * Fuzzy score [0.0..1.0] for offline cached fallback matching.
     */
    fun fuzzyScore(query: String, target: String): Double {
        val nq = normalizeAlphanumeric(stripNetworkAndEditionSuffixes(query))
        val nt = normalizeAlphanumeric(stripNetworkAndEditionSuffixes(target))
        if (nq.isEmpty() || nt.isEmpty()) return 0.0
        if (nq == nt) return 1.0
        if (nt.contains(nq) || nq.contains(nt)) {
            return 0.85 * (minOf(nq.length, nt.length).toDouble() / maxOf(nq.length, nt.length))
        }
        val dist = levenshtein(nq, nt)
        val maxLen = maxOf(nq.length, nt.length)
        return (1.0 - dist.toDouble() / maxLen).coerceAtLeast(0.0)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    /**
     * Loads bundled assets/model_aliases.json and optionally syncs remote GitHub alias updates
     * (cached 7 days on disk, strict 2s timeout). Never blocks startup and gracefully skips errors.
     */
    suspend fun warmPublicAliasesInBackground(context: Context) = withContext(Dispatchers.IO) {
        if (!hasAttemptedPublicAliasWarmup.compareAndSet(false, true)) return@withContext
        val appCtx = context.applicationContext

        // 1. Load bundled asset JSON cleanly
        try {
            appCtx.assets.open(BUNDLED_ALIAS_ASSET).bufferedReader(Charsets.UTF_8).use { reader ->
                val bundledJson = reader.readText()
                if (bundledJson.isNotBlank()) {
                    parseAliasJson(bundledJson)
                }
            }
        } catch (_: Throwable) {}

        // 2. Load disk-cached remote alias JSON if still fresh
        val cacheFile = File(appCtx.cacheDir, PUBLIC_ALIAS_CACHE_FILE)
        try {
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                parseAliasJson(cacheFile.readText(Charsets.UTF_8))
                val age = System.currentTimeMillis() - cacheFile.lastModified()
                if (age < PUBLIC_ALIAS_TTL_MS) return@withContext
            }
        } catch (_: Throwable) {}

        try {
            val client = NetworkHelper.createShortTimeoutClient(timeoutSeconds = 2)
            val request = Request.Builder()
                .url(PUBLIC_ALIAS_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "GlassFinder-Android")
                .build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        parseAliasJson(body)
                        cacheFile.writeText(body, Charsets.UTF_8)
                    }
                }
            }
        } catch (_: Exception) {
            // Gracefully skip if offline or repo JSON is absent
        }
    }

    private fun parseAliasJson(jsonStr: String) {
        val obj = JSONObject(jsonStr)
        val arr = obj.optJSONArray("groups") ?: return
        val groups = ArrayList<List<String>>(arr.length())
        for (i in 0 until arr.length()) {
            val itemArr = arr.optJSONArray(i) ?: continue
            val group = ArrayList<String>(itemArr.length())
            for (j in 0 until itemArr.length()) {
                val model = itemArr.optString(j, "").trim()
                if (model.isNotEmpty()) group.add(model)
            }
            if (group.size >= 2) groups.add(group)
        }
        if (groups.isNotEmpty()) {
            registerAliasGroups(groups)
        }
    }

    fun clearResolvedCache() {
        resolvedQueryCache.evictAll()
    }
}
