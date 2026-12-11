package com.glassfinderpro.aakif

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

@Immutable
data class ModelCodeMatch(
    val detectedCode: String,
    val marketingName: String,
    val isExactMatch: Boolean,
    val isKnownCode: Boolean
)

/**
 * Offline hardware model code extractor and mapper (0 MB extra dependency).
 * Lazily loads `assets/model_codes.json` once on Dispatchers.IO and extracts
 * printed hardware codes (Samsung SM-*, Vivo/iQOO V/I####, Xiaomi/Redmi/POCO,
 * OPPO/OnePlus CPH####, Realme RMX####, Motorola XT####, Apple A####, Nothing/Pixel).
 */
object ModelCodeMapper {

    private const val ASSET_FILE_NAME = "model_codes.json"

    // Pre-compiled Regex patterns (allocated once; zero per-frame allocations)
    private val SAMSUNG_REGEX = Regex("""(?i)\b(SM-[A-Z]\d{3}[A-Z0-9]{0,3}|SM[A-Z]\d{3}[A-Z0-9]{0,3})\b""")
    private val VIVO_IQOO_REGEX = Regex("""(?i)\b([VI]\d{4}[A-Z]?)\b""")
    private val XIAOMI_REGEX = Regex("""(?i)\b(\d{4,5}[A-Z0-9]{4,6}[IGCEOYH]?)\b""")
    private val OPPO_ONEPLUS_REGEX = Regex("""(?i)\b(CPH\d{4}|P[A-Z]{2}\d{3})\b""")
    private val REALME_REGEX = Regex("""(?i)\b(RMX\d{4}[A-Z]?)\b""")
    private val MOTOROLA_REGEX = Regex("""(?i)\b(XT\d{4}(?:-\d+)?)\b""")
    private val APPLE_REGEX = Regex("""(?i)\b(A[23]\d{3})\b""")
    private val NOTHING_REGEX = Regex("""(?i)\b(A0\d{2}|A1\d{2}P?)\b""")
    private val PIXEL_REGEX = Regex("""(?i)\b(G[A-Z0-9]{4})\b""")

    private val REGION_SUFFIX_REGEX = Regex("""(?i)(/DS|/DSN|/N|/B|/E|/F|/G|/U|/U1|/W|-\d+)$""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val HAS_LETTER_REGEX = Regex("""[A-Z]""")
    private val HAS_DIGIT_REGEX = Regex("""\d""")

    private val loadMutex = Mutex()
    private val isLoaded = AtomicBoolean(false)

    // Primary map: normalized key (e.g. "SM-A556E", "V2321") -> marketing name
    private val exactMap = ConcurrentHashMap<String, String>()
    // Compact map without hyphens (e.g. "SMA556E") -> marketing name
    private val compactMap = ConcurrentHashMap<String, String>()
    // Base prefix map (e.g. "SMA556", "2312DRA50") -> marketing name for regional suffix fallback
    private val prefixMap = ConcurrentHashMap<String, String>()

    // Minimal safety fallback if assets are somehow unavailable
    private val fallbackSeed: Map<String, String> = mapOf(
        "V2321" to "Vivo T2 Pro",
        "V2334" to "Vivo T3",
        "V2338" to "Vivo T3x",
        "SM-A556E" to "Samsung Galaxy A55",
        "SM-A356E" to "Samsung Galaxy A35",
        "SM-S928B" to "Samsung Galaxy S24 Ultra",
        "2312DRA50I" to "Redmi Note 13 Pro",
        "CPH2591" to "OnePlus 12R",
        "CPH2613" to "OnePlus Nord CE 4",
        "RMX3890" to "Realme Narzo 70 Pro",
        "A3106" to "iPhone 15",
        "XT2427" to "Moto Edge 50 Pro",
        "A065" to "Nothing Phone 2",
        "A142" to "Nothing Phone 2a"
    )

    suspend fun ensureLoaded(context: Context) {
        if (isLoaded.get()) return
        withContext(Dispatchers.IO) {
            loadMutex.withLock {
                if (isLoaded.get()) return@withLock
                try {
                    val jsonText = context.applicationContext.assets
                        .open(ASSET_FILE_NAME)
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    val jsonObj = JSONObject(jsonText)
                    val keys = jsonObj.keys()
                    while (keys.hasNext()) {
                        val rawKey = keys.next()
                        val modelName = jsonObj.optString(rawKey, "").trim()
                        if (rawKey.isNotBlank() && modelName.isNotEmpty()) {
                            registerEntry(rawKey, modelName)
                        }
                    }
                } catch (_: Throwable) {
                    fallbackSeed.forEach { (k, v) -> registerEntry(k, v) }
                } finally {
                    if (exactMap.isEmpty()) {
                        fallbackSeed.forEach { (k, v) -> registerEntry(k, v) }
                    }
                    isLoaded.set(true)
                }
            }
        }
    }

    private fun registerEntry(rawCode: String, marketingName: String) {
        val norm = normalizeCode(rawCode)
        if (norm.isEmpty()) return
        exactMap[norm] = marketingName
        val compact = norm.replace("-", "")
        compactMap[compact] = marketingName
        val basePrefix = deriveRegionalBase(compact)
        if (basePrefix != null && !prefixMap.containsKey(basePrefix)) {
            prefixMap[basePrefix] = marketingName
        }
    }

    fun normalizeCode(raw: String): String {
        var cleaned = raw.trim()
            .uppercase(Locale.US)
            .replace(WHITESPACE_REGEX, "")
            .replace("—", "-")
            .replace("–", "-")
            .replace("_", "-")

        // Strip common dual-SIM suffixes like /DS, /DSN
        cleaned = cleaned.substringBefore("/")

        // Normalize Samsung SMXXXXX -> SM-XXXXX
        if (cleaned.startsWith("SM") && cleaned.length >= 6 && cleaned[2] != '-') {
            cleaned = "SM-" + cleaned.substring(2)
        }
        // Normalize Motorola XT2427-3 -> XT2427
        if (cleaned.startsWith("XT") && cleaned.contains("-")) {
            cleaned = cleaned.substringBefore("-")
        }
        return cleaned
    }

    private fun deriveRegionalBase(compactUppercase: String): String? {
        return when {
            // Samsung SMA556E -> SMA556
            compactUppercase.startsWith("SM") && compactUppercase.length >= 7 -> {
                compactUppercase.take(6)
            }
            // Xiaomi/Redmi/POCO 2312DRA50I -> 2312DRA50
            compactUppercase.length >= 9 && compactUppercase[0].isDigit() -> {
                compactUppercase.dropLast(1)
            }
            // Vivo/iQOO V2321A -> V2321
            (compactUppercase.startsWith("V") || compactUppercase.startsWith("I")) &&
                compactUppercase.length == 6 && compactUppercase.last().isLetter() -> {
                compactUppercase.dropLast(1)
            }
            else -> null
        }
    }

    /**
     * Returns a non-blocking snapshot of known marketing model names loaded from assets/model_codes.json
     * (or the fallback seed if assets have not been hydrated yet). Used for fast N-best voice scoring.
     */
    fun getKnownMarketingNamesSnapshot(): Set<String> {
        return if (exactMap.isNotEmpty()) {
            exactMap.values.toSet()
        } else {
            fallbackSeed.values.toSet()
        }
    }

    /**
     * Resolves a single hardware code (from OCR or manual input) to a marketing name.
     */
    suspend fun resolve(context: Context, rawCode: String): ModelCodeMatch? {
        ensureLoaded(context)
        return resolveInternal(rawCode)
    }

    private fun resolveInternal(rawCode: String): ModelCodeMatch? {
        val norm = normalizeCode(rawCode)
        if (norm.length < 4) return null

        // 1. Direct exact lookup
        exactMap[norm]?.let { name ->
            return ModelCodeMatch(
                detectedCode = norm,
                marketingName = name,
                isExactMatch = true,
                isKnownCode = true
            )
        }

        // 2. Hyphen-stripped compact lookup
        val compact = norm.replace("-", "")
        compactMap[compact]?.let { name ->
            return ModelCodeMatch(
                detectedCode = norm,
                marketingName = name,
                isExactMatch = true,
                isKnownCode = true
            )
        }

        // 3. Strip regional suffix (e.g., SM-A556B -> SM-A556 -> Samsung Galaxy A55)
        val stripped = norm.replace(REGION_SUFFIX_REGEX, "").replace("-", "")
        if (stripped.length >= 4) {
            compactMap[stripped]?.let { name ->
                return ModelCodeMatch(
                    detectedCode = norm,
                    marketingName = name,
                    isExactMatch = false,
                    isKnownCode = true
                )
            }
        }

        // 4. Fuzzy base prefix lookup (different regional trailing letter)
        val basePrefix = deriveRegionalBase(compact)
        if (basePrefix != null) {
            prefixMap[basePrefix]?.let { name ->
                return ModelCodeMatch(
                    detectedCode = norm,
                    marketingName = name,
                    isExactMatch = false,
                    isKnownCode = true
                )
            }
        }

        return null
    }

    /**
     * Extracts the highest-confidence smartphone hardware model code from noisy ML Kit OCR text.
     * Prioritizes exact DB matches -> regional variant matches -> structured raw hardware codes.
     */
    suspend fun extractBestMatchFromOcr(context: Context, ocrText: String): ModelCodeMatch? {
        if (ocrText.isBlank()) return null
        ensureLoaded(context)

        val candidates = LinkedHashSet<String>()
        val text = ocrText.uppercase(Locale.US)

        // Collect structured hardware code matches in brand specificity order
        val highConfidenceRegexes = listOf(
            SAMSUNG_REGEX,
            OPPO_ONEPLUS_REGEX,
            REALME_REGEX,
            MOTOROLA_REGEX,
            VIVO_IQOO_REGEX,
            XIAOMI_REGEX,
            APPLE_REGEX,
            NOTHING_REGEX
        )

        for (regex in highConfidenceRegexes) {
            regex.findAll(text).forEach { m ->
                val token = m.groupValues.getOrNull(1)?.trim().orEmpty()
                if (isPlausibleModelCode(token)) {
                    candidates.add(normalizeCode(token))
                }
            }
        }

        // Pixel codes (5-char Gxxxx) only count when present in exactMap to avoid false word hits
        PIXEL_REGEX.findAll(text).forEach { m ->
            val token = normalizeCode(m.groupValues.getOrNull(1).orEmpty())
            if (exactMap.containsKey(token)) {
                candidates.add(token)
            }
        }

        if (candidates.isEmpty()) return null

        var bestVariantMatch: ModelCodeMatch? = null
        var firstStructuredUnknown: String? = null

        for (code in candidates) {
            val resolved = resolveInternal(code)
            if (resolved != null) {
                if (resolved.isExactMatch) return resolved
                if (bestVariantMatch == null) bestVariantMatch = resolved
            } else if (firstStructuredUnknown == null && isStrongUnknownHardwareCode(code)) {
                firstStructuredUnknown = code
            }
        }

        if (bestVariantMatch != null) return bestVariantMatch

        return firstStructuredUnknown?.let { code ->
            ModelCodeMatch(
                detectedCode = code,
                marketingName = code,
                isExactMatch = false,
                isKnownCode = false
            )
        }
    }

    private fun isPlausibleModelCode(token: String): Boolean {
        if (token.length < 4 || token.length > 15) return false
        // Must contain both letters and digits so dates, IMEIs, prices, or plain words are skipped
        if (!HAS_LETTER_REGEX.containsMatchIn(token) || !HAS_DIGIT_REGEX.containsMatchIn(token)) {
            return false
        }
        // Reject pure serial-like 10+ digit strings with a single letter
        val digitCount = token.count { it.isDigit() }
        if (digitCount > 9) return false
        return true
    }

    private fun isStrongUnknownHardwareCode(normalizedCode: String): Boolean {
        return normalizedCode.startsWith("SM-") ||
            normalizedCode.startsWith("CPH") ||
            normalizedCode.startsWith("RMX") ||
            normalizedCode.startsWith("XT") ||
            (normalizedCode.startsWith("V") && normalizedCode.length == 5 && normalizedCode.drop(1).all { it.isDigit() })
    }
}
