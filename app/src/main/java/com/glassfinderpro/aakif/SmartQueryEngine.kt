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
data class NormalizedQueryResult(
    val originalQuery: String,
    val correctedQuery: String,
    val coreQuery: String,
    val wasTypoCorrected: Boolean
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
 * Shared smart multi-fallback query builder + Brand Typo & Phonetic Auto-Corrector +
 * 160+ Indian/Global twin-phone alias resolver used by Meibo, NE-Minute, Voice Search, and AI Response.
 */
object SmartQueryEngine {

    // Optional zero-key public alias JSON hosted on GitHub (gracefully skipped if offline or missing)
    private const val PUBLIC_ALIAS_URL =
        "https://raw.githubusercontent.com/${AppUpdateManager.GITHUB_OWNER}/${AppUpdateManager.GITHUB_REPO}/main/app/src/main/assets/model_aliases.json"
    private const val BUNDLED_ALIAS_ASSET = "model_aliases.json"
    private const val PUBLIC_ALIAS_CACHE_FILE = "public_model_aliases_v3.json"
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

    // Pre-compiled Chinese catalog & OCR typo cleanup rules (zero per-call allocation)
    private val CHINESE_BRAND_RULES: List<Pair<Regex, String>> = listOf(
        Regex("摩托罗拉") to "MOTOROLA ",
        Regex("诺基亚") to "NOKIA ",
        Regex("努比亚") to "NUBIA ",
        Regex("荣耀") to "HONOR ",
        Regex("小米") to "XIAOMI ",
        Regex("红米") to "REDMI ",
        Regex("华为") to "HUAWEI ",
        Regex("一加") to "ONEPLUS ",
        Regex("真我") to "REALME ",
        Regex("三星") to "SAMSUNG ",
        Regex("苹果") to "IPHONE ",
        Regex("魅族") to "MEIZU ",
        Regex("中兴") to "ZTE ",
        Regex("联想") to "LENOVO ",
        Regex("传音") to "TECNO ",
        Regex("欧珀") to "OPPO ",
        Regex("维沃") to "VIVO "
    )

    private val CHINESE_GLASS_TERM_RULES: List<Pair<Regex, String>> = listOf(
        Regex("""[(（\[]?\s*0\.\d+\s*(?:mm)?\s*玻璃\s*[)）\]]?""", RegexOption.IGNORE_CASE) to " ",
        Regex("""[(（\[]?\s*开槽通用款?\s*[)）\]]?""") to " (Universal Notch) ",
        Regex("""[(（\[]?\s*开槽\s*[)）\]]?""") to " (Notch) ",
        Regex("""[(（\[]?\s*通用款?\s*[)）\]]?""") to " (Universal) ",
        Regex("""[(（\[]?\s*(?:曲面|曲屏)\s*[)）\]]?""") to " (Curved) ",
        Regex("""[(（\[]?\s*直屏\s*[)）\]]?""") to " (Flat) ",
        Regex("""[(（\[]?\s*全胶\s*[)）\]]?""") to " (Full Glue) ",
        Regex("""[(（\[]?\s*高清\s*[)）\]]?""") to " (Clear) ",
        Regex("""[(（\[]?\s*防窥\s*[)）\]]?""") to " (Privacy) ",
        Regex("""[(（\[]?\s*(?:钢化膜|保护膜|贴膜|防爆膜|玻璃)\s*[)）\]]?""") to " ",
        Regex("""[（【]""") to " (",
        Regex("""[）】]""") to ") ",
        Regex("""[、，。；：]""") to " "
    )

    private val CJK_RESIDUE_REGEX = Regex("""[\u4E00-\u9FFF\u3400-\u4DBF\u3000-\u303F]+""")
    private val OCR_1ITE_REGEX = Regex("""(?i)(\d)[1Il|]ite\b""")
    private val OCR_MERGED_TIER_AFTER_DIGIT_REGEX = Regex(
        """(?i)(\d)(lite|pro\s*max|pro\+|pro\s*plus|pro|ultra|plus|smart|play|neo|mini|max|air|prime|turbo|edge|note)\b"""
    )
    private val BRAND_MERGED_MODEL_REGEX = Regex(
        """(?i)\b(HONOR|XIAOMI|REDMI|HUAWEI|ONEPLUS|REALME|SAMSUNG|IPHONE|MEIZU|NUBIA|MOTOROLA|NOKIA|ZTE|LENOVO|OPPO|VIVO|POCO|TECNO|INFINIX|IQOO|ITEL)(\d|[A-Z]\d)"""
    )
    private val PAREN_SPEC_TAG_REGEX = Regex(
        """(?i)\s*\((?:curved|flat|full\s*glue|clear|privacy|glass|0\.\d+\s*mm?|uv|hd|matte|china|global|india|indian|intl|international|cn|in|eu|us|4g|5g|lte|nfc|dual\s*sim|display\s*size\s*match[^)]*)\)\s*"""
    )
    private val PAREN_GLASS_NOTE_REGEX = Regex(
        """(?i)\s*\((?:universal(?:\s+notch)?|notch|curved|flat|full\s*glue|clear|privacy|glass)\)\s*"""
    )
    private val EMPTY_PARENS_REGEX = Regex("""\(\s*\)""")
    private val UPPERCASE_MODEL_CODE_TOKEN_REGEX = Regex("""(?i)^[a-z]\d+[a-z]{0,2}$|^\d+[a-z]{1,2}$""")
    private val MODEL_CODE_TRAILING_VARIANT_REGEX = Regex("""^([a-zA-Z]?\d+)([sxeicaSXEICA])$""")
    private val REDUNDANT_SUBBRAND_RULES: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)\bvivo\s+iqoo\b""") to "iQOO",
        Regex("""(?i)\bxiaomi\s+redmi\b""") to "Redmi",
        Regex("""(?i)\bxiaomi\s+poco\b""") to "POCO",
        Regex("""(?i)\bnothing\s+cmf\b""") to "CMF",
        Regex("""(?i)\boppo\s+realme\b""") to "Realme",
        Regex("""(?i)\bhuawei\s+honor\b""") to "Honor",
        Regex("""(?i)\b(?:vivo|oppo|realme|xiaomi|redmi|samsung|honor)\s+(iqoo|nothing|cmf|poco|redmi|realme|oppo|oneplus|samsung|honor|moto|motorola|tecno|infinix|itel|pixel|iphone|ipad)\b""") to "$1",
        Regex("""(?i)\b(?:vivo|oppo|realme|xiaomi|redmi|samsung|honor)\s+phone\s+(\d+[a-z]?(?:\s+(?:pro|plus|lite|mini))?)\b""") to "Nothing Phone $1",
        Regex("""(?i)\b(?:vivo|oppo|realme|xiaomi|redmi|samsung|honor)\s+mt\s+([a-z]?\d+[a-z]?)\b""") to "Motorola $1",
        Regex("""(?i)^mt\s+([a-z]?\d+[a-z]?)""") to "Motorola $1",
        Regex("""(?i)^phone\s+(\d+[a-z]?(?:\s+(?:pro|plus|lite|mini))?)\b""") to "Nothing Phone $1"
    )
    private val GLUED_SERIES_NUMBER_REGEX = Regex(
        """(?i)\b(neo|note|spark|camon|pova|reno|nord|edge|narzo|zero|hot|smart|pad|tab|pixel|iphone|ipad|ace|gt|find|magic|nova|mate|blade|moto)(\d+[a-z]?)\b"""
    )
    private val REGIONAL_EDITION_WORDS_REGEX = Regex(
        """(?i)\b(5g|4g|lte|nfc|uw|global|china|cn|india|indian|intl|international|edition|dual\s+sim|version)\b"""
    )
    private val VARIANT_WORD_SET = setOf(
        "pro", "ultra", "plus", "lite", "play", "neo", "mini", "max",
        "fe", "se", "turbo", "air", "prime", "power", "smart", "edge",
        "fusion", "go", "youth", "elite", "gt", "ce", "s", "x", "e", "c", "i", "r"
    )
    private val SERIES_TOKEN_WITH_LETTER_VARIANT_REGEX = Regex("""^([a-z]*\d+)([xseciar])$""")

    // Pre-compiled strict canonical variant & catalog noise regexes
    private val CANONICAL_PAREN_NOTES_REGEX = Regex("""\([^)]*\)|\[[^\]]*]|（[^）]*）|【[^】]*】""")
    private val CANONICAL_TRAILING_NETWORK_REGEX = Regex(
        """(?i)(?:[\s\-/]+(?:5g\s*/\s*4g|4g\s*/\s*5g|5g|4g|lte))+$"""
    )
    private val CANONICAL_PUNCT_REGEX = Regex("""[^A-Z0-9+\s]""")
    private val CATALOG_NOISE_EXACT_REGEX = Regex(
        """(?i)^(?:one\s*minute|ne[- ]?minute|300c|bdl|ag\s*glass|hd\s*glass|privacy(?:\s*glass)?|tempered\s*glass|clear\s*glass|matte\s*glass|uv\s*glass|full\s*glue|special\s*glue|universal(?:\s*notch)?|model\s*code)$"""
    )
    private val CATALOG_MOLD_CODE_REGEX = Regex(
        """(?i)^(?:[a-z]{1,3}-[a-z]{1,4}\d{1,4}[a-z]?|[a-z]\d{3,4}(?:-[a-z0-9]+)?)$"""
    )

    // Tier/Screen Conflict Guard regexes
    private val FLAT_BUDGET_TIER_REGEX = Regex(
        """(?i)(?:\b(lite|play|smart|go|youth|core|mini)\b|\((?:flat)\)|\b[ace]\d{1,2}[a-z]?\b|\b\d{1,2}[ce]\b)"""
    )
    private val CURVED_FLAGSHIP_TIER_REGEX = Regex(
        """(?i)(?:\b(pro\s*max|pro\s*plus|pro\+|pro|ultra|edge|curve|curved|premier)\b|\((?:curved)\))"""
    )

    // Stage 0 — Brand Typo & Phonetic Auto-Correction rules (ordered multi-word first)
    private val BRAND_TYPO_RULES: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)\breal\s+me\b""") to "Realme",
        Regex("""(?i)\bred\s+me\b""") to "Redmi",
        Regex("""(?i)\bone\s+plus\b""") to "OnePlus",
        Regex("""(?i)\bi\s+phone\b""") to "iPhone",
        Regex("""(?i)\bi\s+qoo\b""") to "iQOO",
        Regex("""(?i)\b(techno|tekno|tecnno)\b""") to "Tecno",
        Regex("""(?i)\b(infinx|inphinix|infnix|infinex)\b""") to "Infinix",
        Regex("""(?i)\b(relme|realmi)\b""") to "Realme",
        Regex("""(?i)\b(redme|redmii)\b""") to "Redmi",
        Regex("""(?i)\b(poko|pocco)\b""") to "POCO",
        Regex("""(?i)\b(veevo|vevoo|vivio)\b""") to "Vivo",
        Regex("""(?i)\b(ique|iqoo|iq)\b""") to "iQOO",
        Regex("""(?i)\b(sumsung|samsong|samung|samsng|samsun)\b""") to "Samsung",
        Regex("""(?i)\b(xiomi|xaomi|shomi|shawmi)\b""") to "Xiaomi",
        Regex("""(?i)\b(1plus|onepluse)\b""") to "OnePlus",
        Regex("""(?i)\bmotorola\s+moto\b""") to "Motorola",
        Regex("""(?i)\bmoto\b""") to "Motorola",
        Regex("""(?i)\b(narjo)\b""") to "Narzo",
        Regex("""(?i)\b(cammon)\b""") to "Camon"
    )

    private val BRAND_PREFIXES = listOf(
        "samsung galaxy", "xiaomi redmi", "motorola moto", "apple iphone", "google pixel",
        "vivo", "iqoo", "oppo", "realme", "redmi", "xiaomi", "mi", "poco",
        "samsung", "galaxy", "oneplus", "motorola", "moto", "nothing", "cmf",
        "infinix", "tecno", "itel", "apple", "iphone", "google", "pixel",
        "honor", "huawei", "nokia", "lava", "asus", "sony", "hmd"
    ).sortedByDescending { it.length }

    private val BRAND_SINGLE_TOKENS = setOf(
        "vivo", "iqoo", "oppo", "realme", "redmi", "xiaomi", "mi", "poco",
        "samsung", "galaxy", "oneplus", "motorola", "moto", "nothing", "cmf",
        "infinix", "tecno", "itel", "apple", "iphone", "google", "pixel",
        "honor", "huawei", "nokia", "lava", "asus", "sony", "hmd"
    )

    // Built-in core offline Indian & Global rebrand/twin-screen phone aliases (instant fallback even before asset load)
    private val builtInAliasGroups: List<List<String>> = listOf(
        listOf("tecno spark 5 pro", "tecno spark 5", "tecno spark 5 air", "tecno camon 15", "tecno camon 15 pro", "infinix hot 9", "infinix hot 9 pro", "infinix hot 9 play"),
        listOf("tecno spark 10 pro", "tecno camon 20", "tecno camon 20 pro", "infinix hot 30", "infinix note 30"),
        listOf("tecno spark 20", "tecno spark 20c", "tecno spark go 2024", "infinix smart 8", "infinix hot 40i", "itel p55", "itel a70"),
        listOf("tecno pova 5", "tecno pova 5 pro", "infinix note 30 5g", "infinix gt 10 pro"),
        listOf("tecno pova 6", "tecno pova 6 pro", "tecno camon 30", "infinix note 40", "infinix note 40 pro", "infinix gt 20 pro"),
        listOf("vivo t2 pro", "iqoo z7 pro", "vivo s17e"),
        listOf("vivo t3", "iqoo z9", "vivo y200 gt"),
        listOf("vivo t3x", "iqoo z9x", "vivo y58"),
        listOf("vivo t3 lite", "iqoo z9 lite", "vivo y28s", "vivo y28e"),
        listOf("vivo t3 pro", "iqoo z9s pro"),
        listOf("vivo t2", "iqoo z7", "iqoo z7s"),
        listOf("vivo t2x", "iqoo z7x", "vivo y56"),
        listOf("vivo t1", "iqoo z6", "vivo t1 44w"),
        listOf("vivo y200e", "vivo y100 4g", "vivo v30 lite", "vivo y200"),
        listOf("vivo v30", "vivo s18"),
        listOf("vivo v30 pro", "vivo s18 pro"),
        listOf("vivo v40", "vivo v40e", "vivo s19"),
        listOf("vivo v29", "vivo s17"),
        listOf("vivo v27", "vivo v27 pro", "vivo s16"),
        listOf("redmi note 13", "poco x6 neo", "redmi note 13r pro"),
        listOf("redmi note 13 pro", "poco x6"),
        listOf("redmi note 12", "poco x5"),
        listOf("redmi note 12 pro", "redmi note 12 pro+", "poco x5 pro"),
        listOf("redmi note 12 turbo", "poco f5"),
        listOf("redmi turbo 3", "poco f6"),
        listOf("redmi 12", "poco m6 pro", "redmi note 12r"),
        listOf("redmi 13", "poco m6"),
        listOf("redmi 13c", "poco c65"),
        listOf("redmi 12c", "poco c55"),
        listOf("redmi a3", "poco c61"),
        listOf("redmi k50i", "poco x4 gt"),
        listOf("redmi note 11", "redmi note 11s", "poco m4 pro"),
        listOf("realme narzo 60", "realme 11"),
        listOf("realme narzo 60x", "realme 11x"),
        listOf("realme narzo 60 pro", "realme 11 pro"),
        listOf("realme narzo 70", "realme p1", "realme 12"),
        listOf("realme narzo 70 pro", "realme 12+"),
        listOf("realme narzo 70x", "realme 12x", "realme p1x"),
        listOf("realme narzo n55", "realme c55"),
        listOf("realme narzo n53", "realme c53", "realme c51"),
        listOf("realme narzo 50", "realme 8i"),
        listOf("realme p1 pro", "realme 12 pro", "realme 12 pro+"),
        listOf("oneplus nord ce 4", "oppo k12"),
        listOf("oneplus nord ce 4 lite", "oppo k12x"),
        listOf("oneplus nord ce 3 lite", "oneplus nord n30", "realme 10 pro"),
        listOf("oneplus nord 3", "oneplus ace 2v"),
        listOf("oneplus 11r", "oneplus ace 2"),
        listOf("oneplus 12r", "oneplus ace 3"),
        listOf("oneplus 13r", "oneplus ace 5"),
        listOf("oppo f25 pro", "oppo reno 11f"),
        listOf("oppo f27 pro+", "oppo reno 12", "oppo reno 12 pro"),
        listOf("motorola g54", "motorola g64", "moto g54", "moto g64"),
        listOf("motorola edge 50 fusion", "motorola edge 50", "moto edge 50 fusion"),
        listOf("samsung galaxy a55", "samsung galaxy a35", "galaxy a55", "galaxy a35"),
        listOf("samsung galaxy f54", "samsung galaxy m54", "galaxy f54", "galaxy m54"),
        listOf("samsung galaxy a34", "samsung galaxy m34", "samsung galaxy f34", "galaxy a34", "galaxy m34", "galaxy f34"),
        listOf("samsung galaxy a15", "samsung galaxy f15", "samsung galaxy m15", "galaxy a15", "galaxy f15", "galaxy m15"),
        listOf("nothing phone 3a", "nothing phone 3a pro", "nothing phone 3a lite", "cmf phone 2 pro", "nothing cmf phone 2 pro"),
        listOf("nothing phone 2a", "nothing phone 2a plus"),
        listOf("cmf phone 1", "nothing cmf phone 1"),
        listOf("iphone 13", "iphone 13 pro", "iphone 14"),
        listOf("iphone 16", "iphone 15"),
        listOf("honor 200 lite", "honor x8b"),
        listOf("honor x7b", "honor x7c", "honor 90 smart"),
        listOf("honor 90 lite", "honor x8a", "honor x8")
    )

    private val dynamicAliasMap = ConcurrentHashMap<String, List<String>>()
    private val hasLoadedBundledAsset = AtomicBoolean(false)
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

    /**
     * Stage 0 — Brand Typo & Phonetic Auto-Correction.
     * Turns "TECHNO SPARK 5 PRO" -> "Tecno Spark 5 Pro", "SUMSUNG A55" -> "Samsung A55",
     * "REAL ME 12 PRO" -> "Realme 12 Pro", "ONE PLUS 12R" -> "OnePlus 12R", etc.
     */
    fun normalizeBrandTypos(input: String): String {
        if (input.isBlank()) return ""
        var current = MULTI_SPACE_REGEX.replace(input.trim(), " ")
        for ((regex, replacement) in BRAND_TYPO_RULES) {
            if (regex.containsMatchIn(current)) {
                current = regex.replace(current, replacement)
            }
        }
        return MULTI_SPACE_REGEX.replace(current, " ").trim()
    }

    /**
     * Translates Chinese brand/glass catalog labels to clean English, fixes common OCR typos
     * (e.g. "荣耀200LITE" -> "Honor 200 Lite", "荣耀X8B" -> "Honor X8B",
     * "XIAOMI 15 PRO (0.25玻璃)" -> "Xiaomi 15 Pro", "荣耀4001ite" -> "Honor 400 Lite"),
     * and normalizes spacing & display casing.
     */
    fun normalizeCatalogModelLabel(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw.trim()
        for ((regex, replacement) in CHINESE_BRAND_RULES) {
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, replacement)
            }
        }
        for ((regex, replacement) in CHINESE_GLASS_TERM_RULES) {
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, replacement)
            }
        }
        // Strip any remaining untranslated CJK characters so raw Chinese never leaks into UI chips
        if (CJK_RESIDUE_REGEX.containsMatchIn(text)) {
            text = CJK_RESIDUE_REGEX.replace(text, " ")
        }
        text = EMPTY_PARENS_REGEX.replace(text, " ")
        // Fix common OCR typos like "4001ite" -> "400 LITE" and merged tokens like "200LITE" -> "200 LITE"
        text = OCR_1ITE_REGEX.replace(text, "$1 LITE")
        text = OCR_MERGED_TIER_AFTER_DIGIT_REGEX.replace(text, "$1 $2")
        text = BRAND_MERGED_MODEL_REGEX.replace(text, "$1 $2")
        text = normalizeBrandTypos(text)
        text = MULTI_SPACE_REGEX.replace(text, " ")
            .trim()
            .trim('-', '•', '*', ':', '.', '/', '|')
            .trim()
        if (text.isEmpty()) return ""
        return formatDisplayModel(text)
    }

    /**
     * Produces a clean, canonical UI chip label by:
     * - Removing regional/network tags ((China), (Global), 5G, 4G, LTE, etc.)
     * - Collapsing redundant parent+sub-brand prefixes ("Vivo iQOO Z11 5G(China)" -> "iQOO Z11")
     * - Fixing catalog shorthands ("Mt G67" -> "Motorola G67", "Phone 4A" -> "Nothing Phone 4a")
     * - Normalizing glued series names ("iQOO Neo12" -> "iQOO Neo 12") while keeping sub-models
     *   like "iQOO Z11s" and "Vivo T5x" distinct.
     */
    fun normalizeCanonicalChipLabel(raw: String): String {
        if (raw.isBlank()) return ""
        var text = normalizeCatalogModelLabel(raw)
        if (text.isBlank()) return ""
        text = PAREN_SPEC_TAG_REGEX.replace(text, " ")
        text = EMPTY_PARENS_REGEX.replace(text, " ")
        text = REGIONAL_EDITION_WORDS_REGEX.replace(text, " ")
        text = GLUED_SERIES_NUMBER_REGEX.replace(text, "$1 $2")
        for ((regex, replacement) in REDUNDANT_SUBBRAND_RULES) {
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, replacement)
            }
        }
        text = MULTI_SPACE_REGEX.replace(text, " ")
            .trim()
            .trim('-', '•', '*', ':', '.', '/', '|')
            .trim()
        if (text.startsWith("(") && text.endsWith(")") && text.count { it == '(' } == 1 && text.count { it == ')' } == 1 && text.indexOf('(') == 0) {
            text = text.substring(1, text.length - 1).trim()
        }
        if (text.isEmpty()) return ""
        return formatDisplayModel(text)
    }

    fun stripBrand(raw: String): String {
        if (raw.isBlank()) return ""
        val canonical = normalizeCanonicalChipLabel(raw).ifBlank { normalizeBasic(raw) }
        return dropLeadingBrand(canonical).trim()
    }

    /**
     * Produces a strict normalized comparison key for mold-membership checks and deduplication.
     * "Vivo iQOO Z11 5G", "Vivo iQOO Z11 5g(China)", and "iQOO Z11" all resolve to "iqooz11",
     * while "iQOO Z11s" remains distinct as "iqooz11s".
     * "iQOO Neo12" and "Vivo iQOO Neo 12" both resolve to "iqooneo12".
     */
    fun normalizeModelKeyForMatch(raw: String): String {
        if (raw.isBlank()) return ""
        val canonical = normalizeCanonicalChipLabel(raw)
        val withoutGlassNote = PAREN_GLASS_NOTE_REGEX.replace(canonical, " ").trim().ifEmpty { canonical }
        val noFillers = stripFillerWords(withoutGlassNote).ifEmpty { withoutGlassNote }
        val noSuffix = stripNetworkAndEditionSuffixes(noFillers).ifEmpty { noFillers }
        return normalizeAlphanumeric(noSuffix)
    }

    /**
     * Matches a catalog model entry (e.g., "VIVO Y04") against precomputed target keys
     * (e.g., {"y04", "vivoy04"}) using BOTH full key AND brand-stripped canonical key,
     * while enforcing exact suffix/number boundaries so "Y04" never matches "Y04S" or "Y104".
     */
    fun matchesExactModelOrBrandStripped(
        candidate: String,
        targetKeys: Set<String>,
        searchedNoBrandKey: String,
        searchedBrand: String? = null,
        resolvedBrand: String? = null
    ): Boolean {
        if (candidate.isBlank() || targetKeys.isEmpty()) return false
        val fullKey = normalizeModelKeyForMatch(candidate)
        if (fullKey.isEmpty()) return false
        if (fullKey in targetKeys) return true

        val strippedCand = stripBrand(candidate)
        val strippedKey = normalizeModelKeyForMatch(strippedCand)
        if (strippedKey.length < 2) return false

        val candFirstWord = normalizeCatalogModelLabel(candidate).lowercase(Locale.ROOT).substringBefore(' ')
        val candBrand = if (candFirstWord in BRAND_SINGLE_TOKENS) {
            when (candFirstWord) {
                "galaxy" -> "samsung"
                "moto" -> "motorola"
                "ipad", "apple" -> "iphone"
                "pixel" -> "google"
                else -> candFirstWord
            }
        } else {
            null
        }

        val matchesStrippedTarget = strippedKey in targetKeys ||
            (searchedNoBrandKey.length >= 2 && strippedKey == searchedNoBrandKey)
        if (!matchesStrippedTarget) return false

        val effectiveBrand = searchedBrand ?: resolvedBrand
        return effectiveBrand == null ||
            candBrand == null ||
            candBrand == effectiveBrand ||
            (effectiveBrand == "redmi" && candBrand == "xiaomi") ||
            (effectiveBrand == "xiaomi" && candBrand == "redmi") ||
            (effectiveBrand == "vivo" && candBrand == "iqoo") ||
            (effectiveBrand == "iqoo" && candBrand == "vivo")
    }

    /**
     * Strict canonical variant normalizer:
     * - Translates Chinese brand prefixes (荣耀 -> HONOR, 小米 -> XIAOMI, 红米 -> REDMI, etc.)
     * - Removes parenthetical/bracket notes ((0.25玻璃), (India), (China), (5G))
     * - Uppercases and trims punctuation
     * - Strips trailing network tokens (5G, 4G, LTE) ONLY — preserving ALL model variant suffixes
     *   (X, PRO, PRO+, PLUS, LITE, ULTRA, MAX, MINI, NEO, FE, E, S, I, C, SE, PLAY, PRIME, TURBO).
     */
    fun canonicalVariantKey(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw.trim()
        for ((regex, replacement) in CHINESE_BRAND_RULES) {
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, replacement)
            }
        }
        text = CANONICAL_PAREN_NOTES_REGEX.replace(text, " ")
        if (CJK_RESIDUE_REGEX.containsMatchIn(text)) {
            text = CJK_RESIDUE_REGEX.replace(text, " ")
        }
        text = normalizeBrandTypos(text)
        text = text.uppercase(Locale.ROOT)
        text = CANONICAL_PUNCT_REGEX.replace(text, " ")
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        text = CANONICAL_TRAILING_NETWORK_REGEX.replace(text, "").trim()
        // Normalize redundant parent+subbrand prefixes (e.g. "SAMSUNG GALAXY S24" -> "SAMSUNG S24",
        // "XIAOMI REDMI NOTE 13" -> "REDMI NOTE 13", "VIVO IQOO Z9" -> "IQOO Z9")
        text = when {
            text.startsWith("SAMSUNG GALAXY ") -> "SAMSUNG " + text.removePrefix("SAMSUNG GALAXY ").trim()
            text.startsWith("GALAXY ") -> "SAMSUNG " + text.removePrefix("GALAXY ").trim()
            text.startsWith("XIAOMI REDMI ") -> "REDMI " + text.removePrefix("XIAOMI REDMI ").trim()
            text.startsWith("XIAOMI POCO ") -> "POCO " + text.removePrefix("XIAOMI POCO ").trim()
            text.startsWith("VIVO IQOO ") -> "IQOO " + text.removePrefix("VIVO IQOO ").trim()
            text.startsWith("NOTHING CMF ") -> "CMF " + text.removePrefix("NOTHING CMF ").trim()
            text.startsWith("OPPO REALME ") -> "REALME " + text.removePrefix("OPPO REALME ").trim()
            text.startsWith("HUAWEI HONOR ") -> "HONOR " + text.removePrefix("HUAWEI HONOR ").trim()
            text.startsWith("MOTOROLA MOTO ") -> "MOTOROLA " + text.removePrefix("MOTOROLA MOTO ").trim()
            text.startsWith("MOTO ") -> "MOTOROLA " + text.removePrefix("MOTO ").trim()
            text.startsWith("MT ") -> "MOTOROLA " + text.removePrefix("MT ").trim()
            text.startsWith("1+ ") -> "ONEPLUS " + text.removePrefix("1+ ").trim()
            text.startsWith("OP ") -> "OPPO " + text.removePrefix("OP ").trim()
            text.startsWith("VI ") -> "VIVO " + text.removePrefix("VI ").trim()
            text.startsWith("SAM ") -> "SAMSUNG " + text.removePrefix("SAM ").trim()
            else -> text
        }
        return MULTI_SPACE_REGEX.replace(text, " ").trim()
    }

    /**
     * Brand-stripped canonical variant key (e.g., `"VIVO T5"` -> `"T5"`, `"VIVO T5X"` -> `"T5X"`,
     * `"VIVO T5 PRO"` -> `"T5 PRO"`).
     */
    fun canonicalVariantKeyNoBrand(raw: String): String {
        val full = canonicalVariantKey(raw)
        if (full.isEmpty()) return ""
        val firstSpace = full.indexOf(' ')
        if (firstSpace <= 0) return full
        val firstToken = full.substring(0, firstSpace).lowercase(Locale.ROOT)
        return if (firstToken in BRAND_SINGLE_TOKENS && firstToken != "iphone" && firstToken != "ipad" && firstToken != "pixel") {
            val rest = full.substring(firstSpace + 1).trim()
            if (rest.length >= 2) rest else full
        } else {
            full
        }
    }

    private fun extractCanonicalBrand(canonicalFull: String): String? {
        if (canonicalFull.isEmpty()) return null
        val firstToken = canonicalFull.substringBefore(' ').lowercase(Locale.ROOT)
        return when (firstToken) {
            "galaxy" -> "samsung"
            "moto", "mt" -> "motorola"
            "iphone", "ipad", "apple" -> "apple"
            "pixel", "google" -> "google"
            "mi" -> "xiaomi"
            in BRAND_SINGLE_TOKENS -> firstToken
            else -> null
        }
    }

    /**
     * Strict exact-variant matcher:
     * Returns true IF AND ONLY IF [candidate] matches [targetModel] (or one of [knownAliases])
     * with exact canonical variant equality (comparing full key and brand-stripped key when brands
     * do not conflict). Never treats `"T5"` as a match for `"T5X"`, `"T5 PRO"`, or `"T5 LITE"`.
     */
    fun matchesExactModelVariant(
        candidate: String,
        targetModel: String,
        knownAliases: Collection<String> = emptyList()
    ): Boolean {
        val candFull = canonicalVariantKey(candidate)
        if (candFull.length < 2) return false
        val candNoBrand = canonicalVariantKeyNoBrand(candFull)
        val candBrand = extractCanonicalBrand(candFull)
        val candCompact = candFull.replace(" ", "")
        val candNoBrandCompact = candNoBrand.replace(" ", "")

        fun matchesTarget(rawTarget: String): Boolean {
            val targetFull = canonicalVariantKey(rawTarget)
            if (targetFull.length < 2) return false
            val targetNoBrand = canonicalVariantKeyNoBrand(targetFull)
            val targetBrand = extractCanonicalBrand(targetFull)

            if (candFull == targetFull || candCompact == targetFull.replace(" ", "")) {
                return true
            }
            if (candBrand != null && targetBrand != null && candBrand != targetBrand) {
                return false
            }
            val targetNoBrandCompact = targetNoBrand.replace(" ", "")
            return candNoBrand.length >= 2 &&
                targetNoBrand.length >= 2 &&
                (candNoBrand == targetNoBrand || candNoBrandCompact == targetNoBrandCompact)
        }

        if (matchesTarget(targetModel)) return true
        return knownAliases.any { alias -> alias.isNotBlank() && matchesTarget(alias) }
    }

    /**
     * Filters non-device catalog noise (`One Minute`, `300C`, `BDL`, `AG Glass`, `HD Glass`,
     * `Privacy`, mold codes like `F-vi04`, `W-V15`, `P-OP21`).
     */
    fun isCatalogNoiseLabel(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.length < 2) return true
        if (CATALOG_NOISE_EXACT_REGEX.matches(trimmed)) return true
        if (CATALOG_MOLD_CODE_REGEX.matches(trimmed.replace(" ", ""))) return true
        if (ExactModelMatcher.isGlassCodeOrNonModel(trimmed)) return true
        return false
    }

    private data class SeriesSignature(
        val brandFamily: String?,
        val seriesBase: String,
        val variantTag: String
    )

    private fun extractSeriesSignature(model: String): SeriesSignature? {
        val canonical = normalizeCanonicalChipLabel(model)
        if (canonical.isBlank()) return null
        val lower = canonical.lowercase(Locale.ROOT)
        val firstWord = lower.substringBefore(' ')
        val brandFamily = when (firstWord) {
            "vivo", "iqoo" -> firstWord
            "samsung", "galaxy" -> "samsung"
            "motorola", "moto" -> "motorola"
            "apple", "iphone", "ipad" -> "apple"
            "google", "pixel" -> "google"
            "nothing", "cmf" -> "nothing"
            in BRAND_SINGLE_TOKENS -> firstWord
            else -> null
        }

        val noBrand = dropLeadingBrand(canonical).lowercase(Locale.ROOT).trim()
        val rawTokens = noBrand.split(MULTI_SPACE_REGEX).filter { it.isNotBlank() }
        if (rawTokens.isEmpty()) return null

        val baseParts = ArrayList<String>(rawTokens.size)
        val variantParts = ArrayList<String>(3)
        var sawNumberToken = false

        for (rawTok in rawTokens) {
            val hasPlusSuffix = rawTok.endsWith("+")
            val cleanTok = rawTok.trimEnd('+')

            if (cleanTok in VARIANT_WORD_SET && sawNumberToken) {
                variantParts.add(cleanTok)
                if (hasPlusSuffix) variantParts.add("plus")
                continue
            }

            val letterVarMatch = SERIES_TOKEN_WITH_LETTER_VARIANT_REGEX.find(cleanTok)
            if (letterVarMatch != null) {
                sawNumberToken = true
                baseParts.add(letterVarMatch.groupValues[1])
                variantParts.add(letterVarMatch.groupValues[2])
                if (hasPlusSuffix) variantParts.add("plus")
                continue
            }

            if (cleanTok.any(Char::isDigit)) {
                sawNumberToken = true
            }
            if (cleanTok.isNotEmpty()) {
                baseParts.add(cleanTok)
            }
            if (hasPlusSuffix) {
                variantParts.add("plus")
            }
        }

        val seriesBase = baseParts.joinToString("")
        if (seriesBase.isEmpty() || !seriesBase.any(Char::isDigit)) return null
        val variantTag = if (variantParts.isEmpty()) "base" else variantParts.joinToString("_")
        return SeriesSignature(brandFamily, seriesBase, variantTag)
    }

    /**
     * Strict Suffix & Variant Isolation (`T5` vs `T5 Pro` vs `T5x` vs `T5e` vs `T5 Lite` vs `T5 Ultra`):
     * Returns true when two models share the same series base (e.g. `t5`, `z11`, `note14`, `x200`)
     * within the same brand family (or brandless) yet belong to DIFFERENT variants (`base` vs `pro`
     * vs `pro_plus` vs `x` vs `e` vs `lite` vs `play` vs `neo` vs `ultra` vs `mini` vs `s`).
     */
    fun hasSeriesVariantConflict(searchedModel: String, candidateModel: String): Boolean {
        val sigA = extractSeriesSignature(searchedModel) ?: return false
        val sigB = extractSeriesSignature(candidateModel) ?: return false
        if (sigA.seriesBase != sigB.seriesBase) return false

        val sameBrandOrUnbranded = sigA.brandFamily == null ||
            sigB.brandFamily == null ||
            sigA.brandFamily == sigB.brandFamily
        if (!sameBrandOrUnbranded) return false

        return sigA.variantTag != sigB.variantTag
    }

    /**
     * Word-boundary model matcher for web retail snippets so `"Vivo T5"` never matches
     * `"Vivo T5 Pro"` or `"Vivo T5x"`, and `"Vivo T5 Pro"` never matches `"Vivo T5 Pro+"`.
     */
    fun containsExactModelWordBoundary(text: String, model: String): Boolean {
        val canonical = normalizeCanonicalChipLabel(model)
        if (canonical.isBlank() || text.isBlank()) return false
        val cleanText = normalizeCatalogModelLabel(text)
        if (cleanText.isBlank()) return false

        fun matchesExactPhrase(phrase: String): Boolean {
            val tokens = phrase.trim().lowercase(Locale.ROOT)
                .split(MULTI_SPACE_REGEX)
                .filter { it.isNotBlank() }
            if (tokens.isEmpty()) return false
            val body = tokens.joinToString("""[\s\-]*""") { Regex.escape(it) }
            val trailingGuard = """(?![a-z0-9+])(?!\s*(?:pro\s*max|pro\+|pro\s*plus|pro\b|ultra\b|plus\b|lite\b|play\b|neo\b|mini\b|max\b|fe\b|se\b|gt\b|ce\b|turbo\b|edge\b|air\b|prime\b|power\b|fusion\b|smart\b))"""
            val regex = Regex("""(?i)(?<![a-z0-9])$body$trailingGuard""")
            return regex.containsMatchIn(cleanText)
        }

        if (matchesExactPhrase(canonical)) return true

        val noBrand = dropLeadingBrand(canonical)
        val firstWord = canonical.substringBefore(' ').lowercase(Locale.ROOT)
        if (noBrand.length >= 2 && !noBrand.equals(canonical, ignoreCase = true) && firstWord in BRAND_SINGLE_TOKENS) {
            val brandPresent = Regex("""(?i)(?<![a-z0-9])${Regex.escape(firstWord)}(?![a-z0-9])""")
                .containsMatchIn(cleanText)
            if (brandPresent && matchesExactPhrase(noBrand)) return true
        }
        return false
    }

    /**
     * Tier/Screen Conflict Guard:
     * Prevents pairing a flat/budget model (Lite, Play, Smart, C, A, E) with a curved flagship
     * (Pro, Pro+, Ultra, Edge, Curved) AND strictly isolates same-series variants (`T5` vs `T5 Pro`
     * vs `T5x` vs `T5e` vs `T5 Lite`) unless explicitly verified together in a factory mold or rebrand.
     */
    fun hasTierOrScreenConflict(searchedModel: String, candidateModel: String): Boolean {
        val searchedClean = normalizeCatalogModelLabel(searchedModel)
        val candidateClean = normalizeCatalogModelLabel(candidateModel)
        if (searchedClean.isBlank() || candidateClean.isBlank()) return false

        if (hasSeriesVariantConflict(searchedClean, candidateClean)) return true

        val searchedFlat = FLAT_BUDGET_TIER_REGEX.containsMatchIn(searchedClean) &&
            !CURVED_FLAGSHIP_TIER_REGEX.containsMatchIn(searchedClean)
        val candidateCurvedFlagship = CURVED_FLAGSHIP_TIER_REGEX.containsMatchIn(candidateClean)
        if (searchedFlat && candidateCurvedFlagship) return true

        val searchedCurvedFlagship = CURVED_FLAGSHIP_TIER_REGEX.containsMatchIn(searchedClean) &&
            !FLAT_BUDGET_TIER_REGEX.containsMatchIn(searchedClean)
        val candidateFlat = FLAT_BUDGET_TIER_REGEX.containsMatchIn(candidateClean) &&
            !CURVED_FLAGSHIP_TIER_REGEX.containsMatchIn(candidateClean)
        if (searchedCurvedFlagship && candidateFlat) return true

        return false
    }

    /**
     * Returns true if two models are explicitly listed together in the verified model_aliases.json database.
     */
    fun areVerifiedTwins(modelA: String, modelB: String): Boolean {
        val keyA = normalizeModelKeyForMatch(modelA)
        val keyB = normalizeModelKeyForMatch(modelB)
        if (keyA.isEmpty() || keyB.isEmpty()) return false
        if (keyA == keyB) return true
        val twins = getAliasGroupModels(modelA, limit = 24)
        return twins.any { normalizeModelKeyForMatch(it) == keyB }
    }

    /**
     * Full Stage 0 normalization returning both corrected query and suffix-stripped core query.
     */
    fun normalizeQueryForAi(rawQuery: String): NormalizedQueryResult {
        val original = MULTI_SPACE_REGEX.replace(rawQuery.trim(), " ")
        if (original.isEmpty()) {
            return NormalizedQueryResult("", "", "", false)
        }
        val translated = normalizeCatalogModelLabel(original).ifEmpty { original }
        val basicOriginal = normalizeRawBasic(translated)
        val typoFixed = normalizeBrandTypos(basicOriginal)
        val noFillers = stripFillerWords(typoFixed).ifEmpty { typoFixed }
        val core = stripNetworkAndEditionSuffixes(noFillers).ifEmpty { noFillers }

        val origAlpha = normalizeAlphanumeric(normalizeRawBasic(original))
        val fixedAlpha = normalizeAlphanumeric(typoFixed)
        val wasTypoCorrected = origAlpha.isNotEmpty() && origAlpha != fixedAlpha

        return NormalizedQueryResult(
            originalQuery = original,
            correctedQuery = formatDisplayModel(typoFixed),
            coreQuery = formatDisplayModel(core),
            wasTypoCorrected = wasTypoCorrected
        )
    }

    /**
     * Synchronously ensures bundled assets/model_aliases.json is loaded on the calling IO thread.
     */
    fun ensureBundledAliasesLoaded(context: Context) {
        if (!hasLoadedBundledAsset.compareAndSet(false, true)) return
        try {
            context.applicationContext.assets.open(BUNDLED_ALIAS_ASSET)
                .bufferedReader(Charsets.UTF_8)
                .use { reader ->
                    val bundledJson = reader.readText()
                    if (bundledJson.isNotBlank()) {
                        parseAliasJson(bundledJson)
                    }
                }
        } catch (_: Throwable) {
            hasLoadedBundledAsset.set(false)
        }
    }

    private fun registerAliasGroups(groups: List<List<String>>) {
        for (group in groups) {
            val cleanedGroup = group
                .map { normalizeRawBasic(it) }
                .filter { it.isNotEmpty() }
                .distinctBy { normalizeAlphanumeric(it) }
            if (cleanedGroup.size < 2) continue

            for (model in cleanedGroup) {
                val keys = buildAliasLookupKeys(model)
                for (key in keys) {
                    if (key.isEmpty()) continue
                    val existing = dynamicAliasMap[key].orEmpty()
                    val merged = (existing + cleanedGroup)
                        .distinctBy { normalizeAlphanumeric(it) }
                    dynamicAliasMap[key] = merged
                }
            }
        }
    }

    private fun buildAliasLookupKeys(model: String): Set<String> {
        val keys = LinkedHashSet<String>()
        val raw = normalizeRawBasic(model)
        val typoFixed = normalizeBrandTypos(raw)
        val stripped = stripNetworkAndEditionSuffixes(typoFixed).ifEmpty { typoFixed }

        fun addKey(s: String) {
            val alpha = normalizeAlphanumeric(s)
            if (alpha.length >= 2) keys.add(alpha)
        }

        addKey(raw)
        addKey(typoFixed)
        addKey(stripped)

        // Ensure "Samsung Galaxy A55" <-> "Galaxy A55" and "Motorola G54" <-> "Moto G54" both resolve
        val lower = stripped.lowercase(Locale.ROOT)
        if (lower.startsWith("samsung galaxy ")) {
            addKey(lower.removePrefix("samsung "))
        } else if (lower.startsWith("galaxy ")) {
            addKey("samsung $lower")
        }
        if (lower.startsWith("motorola ")) {
            addKey("moto " + lower.removePrefix("motorola "))
            addKey("motorola moto " + lower.removePrefix("motorola "))
        } else if (lower.startsWith("moto ")) {
            addKey("motorola " + lower.removePrefix("moto "))
        }
        if (lower.startsWith("apple ")) {
            addKey(lower.removePrefix("apple "))
        }
        if (lower.startsWith("google ")) {
            addKey(lower.removePrefix("google "))
        }
        return keys
    }

    /**
     * Returns a non-blocking snapshot of all known phone model names from built-in and loaded
     * model_aliases.json groups for fast N-best voice hypothesis & fuzzy scoring.
     */
    fun getKnownAliasModelsSnapshot(): Set<String> {
        val out = LinkedHashSet<String>()
        for (group in builtInAliasGroups) {
            group.forEach { out.add(formatDisplayModel(it)) }
        }
        for (aliases in dynamicAliasMap.values) {
            aliases.forEach { out.add(formatDisplayModel(it)) }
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

    private fun normalizeRawBasic(input: String): String {
        if (input.isBlank()) return ""
        val cleaned = SPECIAL_CHARS_REGEX.replace(input, " ")
        return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
    }

    fun normalizeBasic(input: String): String {
        if (input.isBlank()) return ""
        val raw = normalizeRawBasic(input)
        return normalizeBrandTypos(raw)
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

        if (base.contains('-')) {
            out.add(MULTI_SPACE_REGEX.replace(base.replace('-', ' '), " ").trim())
        }

        val mergedTier = ALPHANUM_SPACE_TIER_REGEX.replace(base) { m ->
            "${m.groupValues[1]}${m.groupValues[2].replace(" ", "")}"
        }
        if (!mergedTier.equals(base, ignoreCase = true)) {
            out.add(mergedTier)
        }

        val splitTier = MERGED_TIER_REGEX.replace(base) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        if (!splitTier.equals(base, ignoreCase = true)) {
            out.add(splitTier)
        }

        val splitLetter = TRAILING_LETTER_MERGED_REGEX.replace(base) { m ->
            "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        if (!splitLetter.equals(base, ignoreCase = true)) {
            out.add(splitLetter)
        }

        val mergedLetter = TRAILING_LETTER_SPACED_REGEX.replace(base) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}"
        }
        if (!mergedLetter.equals(base, ignoreCase = true)) {
            out.add(mergedLetter)
        }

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
     * Looks up ALL verified identical-screen twin phones for Stage 1 AI Engine (up to 16 models).
     */
    fun getAliasGroupModels(rawQuery: String, limit: Int = 16): List<String> {
        val normalized = normalizeBasic(rawQuery)
        if (normalized.isEmpty()) return emptyList()
        val stripped = stripNetworkAndEditionSuffixes(stripFillerWords(normalized)).ifEmpty { normalized }
        val noBrand = dropLeadingBrand(stripped)

        val candidatesToCheck = LinkedHashSet<String>().apply {
            add(normalized)
            add(stripped)
            if (noBrand.length >= 3) add(noBrand)
            // Also try Moto <-> Motorola and Galaxy <-> Samsung Galaxy forms
            val lower = stripped.lowercase(Locale.ROOT)
            if (lower.startsWith("motorola ")) add("moto " + lower.removePrefix("motorola "))
            if (lower.startsWith("samsung galaxy ")) add(lower.removePrefix("samsung "))
            if (lower.startsWith("galaxy ")) add("samsung $lower")
        }

        val matchedRaw = LinkedHashMap<String, String>()
        val queryAlpha = normalizeAlphanumeric(stripped)
        val noBrandAlpha = normalizeAlphanumeric(noBrand)

        // Pass 1: Direct exact key hits
        for (cand in candidatesToCheck) {
            val key = normalizeAlphanumeric(cand)
            if (key.isEmpty()) continue
            dynamicAliasMap[key]?.forEach { alias ->
                val aliasKey = normalizeAlphanumeric(alias)
                if (aliasKey.isNotEmpty() && !matchedRaw.containsKey(aliasKey)) {
                    matchedRaw[aliasKey] = formatDisplayModel(alias)
                }
            }
        }

        // Pass 2: Suffix match when user omitted brand (e.g. "Spark 5 Pro" -> "Tecno Spark 5 Pro")
        if (matchedRaw.isEmpty() && noBrandAlpha.length >= 4) {
            for ((mapKey, aliases) in dynamicAliasMap) {
                if (mapKey == noBrandAlpha || mapKey.endsWith(noBrandAlpha)) {
                    aliases.forEach { alias ->
                        val aliasKey = normalizeAlphanumeric(alias)
                        if (aliasKey.isNotEmpty() && !matchedRaw.containsKey(aliasKey)) {
                            matchedRaw[aliasKey] = formatDisplayModel(alias)
                        }
                    }
                    if (matchedRaw.size >= limit) break
                }
            }
        }

        // Deduplicate near-identical prefix variants like "Galaxy A55" + "Samsung Galaxy A55"
        val deduped = ArrayList<String>(matchedRaw.size)
        val seenCore = HashSet<String>()
        for (model in matchedRaw.values) {
            val alpha = normalizeAlphanumeric(model)
            // Skip duplicate copy of the exact searched model (displayed in the ★ top pill)
            if (alpha == queryAlpha) continue
            val canonicalCore = normalizeAlphanumeric(
                model.lowercase(Locale.ROOT)
                    .removePrefix("samsung ")
                    .removePrefix("apple ")
                    .removePrefix("google ")
                    .replace("motorola moto ", "moto ")
                    .replace("motorola ", "moto ")
            )
            if (canonicalCore.isNotEmpty() && seenCore.add(canonicalCore)) {
                deduped.add(model)
            }
        }
        return deduped.take(limit)
    }

    /**
     * Looks up known identical-screen twin phones for any query (brand included or stripped).
     * Used by Meibo / NE-Minute quick suggestion chips.
     */
    fun getAliasSuggestions(rawQuery: String): List<String> = getAliasGroupModels(rawQuery, limit = 6)

    /**
     * Stage 4 — Local Fuzzy Model Matcher across all 160+ alias groups, ModelCodeMapper, and cached catalog items.
     */
    fun findFuzzyLocalModels(
        rawQuery: String,
        extraCatalogModels: Collection<String> = emptyList(),
        limit: Int = 8
    ): List<String> {
        val norm = normalizeQueryForAi(rawQuery)
        val target = norm.coreQuery.ifBlank { norm.correctedQuery }
        if (target.length < 2) return emptyList()

        val targetLower = target.lowercase(Locale.ROOT)
        val targetTokens = targetLower.split(MULTI_SPACE_REGEX).filter { it.length >= 2 }
        val pool = LinkedHashSet<String>()
        pool.addAll(getKnownAliasModelsSnapshot())
        pool.addAll(ModelCodeMapper.getKnownMarketingNamesSnapshot())
        pool.addAll(extraCatalogModels)

        val scored = ArrayList<Pair<String, Double>>()
        for (candidate in pool) {
            val cleanCand = normalizeCatalogModelLabel(candidate)
            if (cleanCand.length < 3) continue
            if (hasTierOrScreenConflict(target, cleanCand) && !areVerifiedTwins(target, cleanCand)) {
                continue
            }
            val baseScore = fuzzyScore(target, cleanCand)
            val candLower = cleanCand.lowercase(Locale.ROOT)
            val tokenOverlap = if (targetTokens.isNotEmpty()) {
                targetTokens.count { tok -> candLower.contains(tok) }.toDouble() / targetTokens.size
            } else {
                0.0
            }
            val combined = (baseScore * 0.65) + (tokenOverlap * 0.35)
            if (combined >= 0.45) {
                scored.add(cleanCand to combined)
            }
        }

        val seen = HashSet<String>()
        val targetAlpha = normalizeModelKeyForMatch(target)
        return scored
            .sortedByDescending { it.second }
            .mapNotNull { (model, _) ->
                val alpha = normalizeModelKeyForMatch(model)
                if (alpha.isEmpty() || alpha == targetAlpha || !seen.add(alpha)) null else model
            }
            .take(limit)
    }

    fun formatDisplayModel(raw: String): String {
        return MULTI_SPACE_REGEX.replace(raw.trim(), " ").split(" ").joinToString(" ") { rawWord ->
            val leading = if (rawWord.startsWith("(")) "(" else ""
            val trailingParen = if (rawWord.endsWith(")") && !rawWord.startsWith("(")) ")" else ""
            val bothParens = if (rawWord.startsWith("(") && rawWord.endsWith(")") && rawWord.length > 2) {
                true
            } else {
                false
            }
            val word = rawWord.trim('(', ')')
            if (word.isEmpty()) return@joinToString rawWord
            val variantMatch = MODEL_CODE_TRAILING_VARIANT_REGEX.matchEntire(word)
            val formattedCore = when {
                word.equals("iqoo", ignoreCase = true) -> "iQOO"
                word.equals("iphone", ignoreCase = true) -> "iPhone"
                word.equals("ipad", ignoreCase = true) -> "iPad"
                word.equals("oneplus", ignoreCase = true) -> "OnePlus"
                word.equals("cmf", ignoreCase = true) -> "CMF"
                word.equals("poco", ignoreCase = true) -> "POCO"
                word.equals("oppo", ignoreCase = true) -> "OPPO"
                word.equals("hmd", ignoreCase = true) -> "HMD"
                word.equals("zte", ignoreCase = true) -> "ZTE"
                word.lowercase(Locale.ROOT) in setOf("fe", "se", "gt", "ce", "xr", "xs", "xl", "nfc", "lte", "5g", "4g") ->
                    word.uppercase(Locale.ROOT)
                variantMatch != null -> {
                    val prefix = variantMatch.groupValues[1].uppercase(Locale.ROOT)
                    val trailing = variantMatch.groupValues[2].lowercase(Locale.ROOT)
                    "$prefix$trailing"
                }
                UPPERCASE_MODEL_CODE_TOKEN_REGEX.matches(word) -> word.uppercase(Locale.ROOT)
                else -> word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
            when {
                bothParens -> "($formattedCore)"
                leading.isNotEmpty() -> "$leading$formattedCore"
                trailingParen.isNotEmpty() -> "$formattedCore$trailingParen"
                else -> formattedCore
            }
        }
    }

    /**
     * Generates the ordered progressive fallback candidate list for a user query.
     */
    fun buildFallbackCandidates(rawQuery: String): List<QueryCandidate> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return emptyList()

        val candidates = ArrayList<QueryCandidate>(18)
        val seenKeys = HashSet<String>()

        fun addCandidate(query: String, step: FallbackStepType, reason: String, isLastResort: Boolean = false) {
            val q = MULTI_SPACE_REGEX.replace(query.trim(), " ")
            if (q.length < 2) return
            val key = q.lowercase(Locale.ROOT)
            if (seenKeys.add(key)) {
                candidates.add(QueryCandidate(q, step, reason, isLastResort))
            }
        }

        // Step 0/1: Brand typo-corrected exact normalized first (so "TECHNO SPARK 5 PRO" tries "Tecno Spark 5 Pro" immediately)
        val basicCorrected = normalizeBasic(trimmed)
        val noFillers = stripFillerWords(basicCorrected).ifEmpty { basicCorrected }
        if (!noFillers.equals(trimmed, ignoreCase = true) && noFillers.isNotEmpty()) {
            addCandidate(noFillers, FallbackStepType.EXACT_NORMALIZED, "auto-corrected brand/query")
        }
        addCandidate(trimmed, FallbackStepType.EXACT_NORMALIZED, "exact match")

        // Step 2: Strip network & edition suffixes (5G, 4G, LTE, India, 2024...)
        val baseForSuffix = if (noFillers.isNotEmpty()) noFillers else basicCorrected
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

        // Motorola <-> Moto bridge candidate for catalogs that index "Moto G54"
        if (primaryCore.lowercase(Locale.ROOT).startsWith("motorola ")) {
            val motoShort = "Moto " + primaryCore.substring("motorola ".length)
            addCandidate(motoShort, FallbackStepType.EXACT_NORMALIZED, "Motorola Moto alias")
        }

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
        val cacheKey = "$scopeTag|${normalizeAlphanumeric(normalizeBasic(raw))}"
        val aliasSuggestions = getAliasSuggestions(raw)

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
                    val reason = if (index == 0 && cand.query.equals(raw, ignoreCase = true)) null else cand.reason
                    if (index > 0 || !cand.query.equals(raw, ignoreCase = true)) {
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
        val nq = normalizeAlphanumeric(stripNetworkAndEditionSuffixes(normalizeBasic(query)))
        val nt = normalizeAlphanumeric(stripNetworkAndEditionSuffixes(normalizeBasic(target)))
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

        ensureBundledAliasesLoaded(appCtx)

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
