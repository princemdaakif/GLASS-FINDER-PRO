package com.glassfinderpro.aakif

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * Supported spare-part compatibility lookup modes inside **AI Display Combo**.
 */
enum class ComboPartType(
    val id: String,
    val label: String,
    val shortLabel: String,
    val promptSubject: String
) {
    DISPLAY_COMBO(
        id = "DISPLAY_COMBO",
        label = "LCD / OLED Combo",
        shortLabel = "Display Combo",
        promptSubject = "display combo LCD OLED folder universal compatible"
    ),
    TOUCH_GLASS(
        id = "TOUCH_GLASS",
        label = "Touch / Folder",
        shortLabel = "Touch / Folder",
        promptSubject = "touch screen glass digitizer folder compatible"
    ),
    BATTERY(
        id = "BATTERY",
        label = "Battery",
        shortLabel = "Battery",
        promptSubject = "battery model code replacement compatible"
    ),
    CHARGING_BOARD(
        id = "CHARGING_BOARD",
        label = "Sub-Board / CC",
        shortLabel = "Charging Board",
        promptSubject = "charging board sub-board CC flex compatible"
    );

    companion object {
        fun fromId(raw: String?): ComboPartType =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: DISPLAY_COMBO
    }
}

enum class ComboConfidence(val label: String) {
    DIRECT_FIT("Direct Fit"),
    SAME_FRAME("Same Frame"),
    VERIFY_FLEX("Verify Flex")
}

@Immutable
data class CompatibleComboModel(
    val name: String,
    val confidence: ComboConfidence = ComboConfidence.VERIFY_FLEX,
    val note: String = ""
)

@Immutable
data class DisplayComboResult(
    val modelKey: String,
    val displayModel: String,
    val partType: ComboPartType,
    val panelSummary: String = "",
    val compatibleModels: List<CompatibleComboModel> = emptyList(),
    val notes: String = "",
    val rawExcerpt: String = "",
    val sourceUrl: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val fromCache: Boolean = false
)

/**
 * Pure Kotlin helper for building safe Google Search AI Mode (`udm=50`) URLs,
 * generating DOM extraction JS (read-only, zero bridges), parsing cross-compatible
 * display combo models, and serializing results for Room offline caching.
 */
object DisplayComboEngine {

    private val NON_ALNUM_SPACE = Regex("[^A-Za-z0-9+()\\-/ ]+")
    private val MULTI_SPACE = Regex("\\s+")

    // Known phone brands for recognizing real cross-compatible model lines reliably
    private val PHONE_BRAND_REGEX = Regex(
        """\b(OPPO|VIVO|REALME|REDMI|XIAOMI|POCO|SAMSUNG|GALAXY|ONEPLUS|IQOO|MOTOROLA|MOTO|INFINIX|TECNO|ITEL|HONOR|HUAWEI|NOKIA|NOTHING|CMF|LAVA|GOOGLE|PIXEL|ASUS|ZTE|NUBIA|LENOVO|SONY|MEIZU)\b""",
        RegexOption.IGNORE_CASE
    )

    // UI/boilerplate phrases emitted by Google Search chrome that must never become model rows
    private val UI_NOISE_PATTERNS = listOf(
        "sign in", "ai mode", "ai overview", "skip to main", "accessibility",
        "search results", "people also ask", "images", "videos", "shopping",
        "news", "more tools", "all filters", "privacy", "terms", "feedback",
        "dive deeper", "ask a follow", "show more", "read more", "learn more",
        "view all", "sources", "related searches", "copyright", "google search",
        "flipkart", "amazon", "youtube", "reddit", "gsmarena", "indiamart",
        "cookie", "before you continue", "accept all", "reject all", "settings",
        "try again", "no results", "disclaimer", "sponsored", "web results",
        "copy link", "share", "helpful", "not helpful", "verify connector",
        "before installing", "technician", "market", "price in india", "buy online"
    )

    private val PANEL_REGEX = Regex(
        """\b(Super\s+AMOLED|LTPO\s+AMOLED|Dynamic\s+AMOLED|Fluid\s+AMOLED|AMOLED|P-OLED|POLED|OLED|IPS\s+LCD|TFT\s+LCD|LTPS\s+LCD|LCD|TFT)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SIZE_REGEX = Regex("""\b([5-7]\.\d{1,2})\s*(?:inch|inches|in|")""", RegexOption.IGNORE_CASE)
    private val HZ_REGEX = Regex("""\b(60|90|120|144|165)\s*Hz\b""", RegexOption.IGNORE_CASE)

    fun normalizeModelKey(raw: String): String {
        return raw.trim()
            .replace(NON_ALNUM_SPACE, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
            .uppercase(Locale.US)
    }

    fun buildCacheKey(modelKey: String, partType: ComboPartType): String {
        return "${normalizeModelKey(modelKey)}::${partType.id}"
    }

    fun buildPrompt(rawModel: String, partType: ComboPartType): String {
        val model = rawModel.trim().replace(MULTI_SPACE, " ").uppercase(Locale.US)
        return when (partType) {
            ComboPartType.DISPLAY_COMBO ->
                "$model ${partType.promptSubject} models list in India. List exact cross-compatible phone models sharing the same display combo / folder, panel type (LCD/OLED), screen size, and flex connector or frame notes as bullet points."
            ComboPartType.TOUCH_GLASS ->
                "$model ${partType.promptSubject} models list in India. List compatible phone models sharing the same touch glass or display folder, panel type, and any fitting notes as bullet points."
            ComboPartType.BATTERY ->
                "$model ${partType.promptSubject} models list in India. Give the battery model code (e.g. BLP/BN/BM/BA), capacity in mAh, and compatible phone models sharing the same battery as bullet points."
            ComboPartType.CHARGING_BOARD ->
                "$model ${partType.promptSubject} models list in India. List compatible phone models sharing the same charging sub-board or CC flex and note any mic/antenna differences as bullet points."
        }
    }

    /**
     * Builds a safely URL-encoded Google Search AI Mode (`udm=50`) URL.
     * Strictly uses `https://www.google.com/search`.
     */
    fun buildAiModeUrl(rawModel: String, partType: ComboPartType): String {
        val fullPrompt = buildPrompt(rawModel, partType)
        val encoded = URLEncoder.encode(fullPrompt, "UTF-8")
        return "https://www.google.com/search?q=$encoded&udm=50&hl=en&gl=in"
    }

    /**
     * Validates that a navigation URL inside the embedded WebView stays strictly HTTPS
     * on expected Google hosts during automated extraction.
     */
    fun isAllowedAutoNavigationUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.trim().lowercase(Locale.US)
        if (!lower.startsWith("https://")) return false
        val afterScheme = lower.removePrefix("https://")
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':')
        return host == "google.com" ||
            host.endsWith(".google.com") ||
            host.endsWith(".google.co.in") ||
            host == "google.co.in" ||
            host.endsWith(".gstatic.com") ||
            host.endsWith(".googleapis.com")
    }

    /**
     * Read-only JavaScript snippet executed via `evaluateJavascript(...)` (no `@JavascriptInterface`).
     * Returns JSON string: `{ status: "ready"|"loading"|"captcha"|"consent", text: "..." }`.
     */
    fun buildExtractionJs(): String = """
        (function() {
            try {
                var href = (window.location.href || '').toLowerCase();
                var body = document.body;
                if (!body) return JSON.stringify({ status: 'loading', text: '' });
                var fullText = (body.innerText || '').trim();
                var lowerText = fullText.toLowerCase();

                if (href.indexOf('/sorry/') !== -1 ||
                    lowerText.indexOf('unusual traffic') !== -1 ||
                    lowerText.indexOf('not a robot') !== -1 ||
                    document.querySelector('form#captcha-form, iframe[src*="recaptcha"]')) {
                    return JSON.stringify({ status: 'captcha', text: fullText.slice(0, 1200) });
                }

                if (href.indexOf('consent.google') !== -1 ||
                    lowerText.indexOf('before you continue to google') !== -1) {
                    return JSON.stringify({ status: 'consent', text: fullText.slice(0, 1200) });
                }

                var selectors = [
                    '[data-container-id="main-col"]',
                    '[data-attrid="SGE"]',
                    '[data-scope-id="turn"]',
                    'main',
                    '#rso',
                    '#search'
                ];
                var best = '';
                for (var i = 0; i < selectors.length; i++) {
                    var el = document.querySelector(selectors[i]);
                    if (el && el.innerText && el.innerText.trim().length > best.length) {
                        best = el.innerText.trim();
                    }
                }
                if (best.length < 180) best = fullText;
                var trimmed = best.slice(0, 12000);
                var status = trimmed.length >= 220 ? 'ready' : 'loading';
                return JSON.stringify({ status: status, text: trimmed });
            } catch (e) {
                return JSON.stringify({ status: 'loading', text: '' });
            }
        })();
    """.trimIndent()

    /**
     * Decodes the raw JSON string returned by `WebView.evaluateJavascript(...)`.
     * Handles Chrome's double-quoted JSON string wrapping safely.
     */
    fun parseJsPayload(evalResult: String?): Pair<String, String> {
        if (evalResult.isNullOrBlank() || evalResult == "null") return "loading" to ""
        return try {
            val unwrapped = if (evalResult.startsWith("\"") && evalResult.endsWith("\"")) {
                JSONArray("[$evalResult]").getString(0)
            } else {
                evalResult
            }
            val obj = JSONObject(unwrapped)
            val status = obj.optString("status", "loading")
            val text = obj.optString("text", "")
            status to text
        } catch (_: Exception) {
            "loading" to ""
        }
    }

    /**
     * Extracts structured panel specs, cross-compatible phone models, confidence tags,
     * and concise technician notes from the scraped Google AI Mode plain text.
     */
    fun extractComboResultFromText(
        rawText: String,
        queryModel: String,
        partType: ComboPartType,
        sourceUrl: String,
        timestampMs: Long = System.currentTimeMillis()
    ): DisplayComboResult {
        val modelKey = normalizeModelKey(queryModel)
        val displayModel = modelKey.ifBlank { queryModel.trim().uppercase(Locale.US) }

        val cleanedLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { it.trim().replace(MULTI_SPACE, " ") }
            .filter { line ->
                line.length in 3..320 && !isUiNoiseLine(line)
            }
            .toList()

        // 1. Detect panel summary (size + panel type + refresh rate)
        val joined = cleanedLines.joinToString(" ")
        val panelMatch = PANEL_REGEX.find(joined)?.value?.uppercase(Locale.US)
            ?.replace("SUPER AMOLED", "Super AMOLED")
            ?.replace("DYNAMIC AMOLED", "Dynamic AMOLED")
            ?.replace("FLUID AMOLED", "Fluid AMOLED")
            ?.replace("LTPO AMOLED", "LTPO AMOLED")
            ?.replace("IPS LCD", "IPS LCD")
            ?.replace("TFT LCD", "TFT LCD")
            ?.replace("LTPS LCD", "LTPS LCD")
            ?: ""
        val sizeMatch = SIZE_REGEX.find(joined)?.groupValues?.getOrNull(1)?.let { "${it}\"" } ?: ""
        val hzMatch = HZ_REGEX.find(joined)?.groupValues?.getOrNull(1)?.let { "${it}Hz" } ?: ""
        val panelSummary = listOf(sizeMatch, panelMatch, hzMatch).filter { it.isNotBlank() }.joinToString(" • ")

        // 2. Parse cross-compatible models
        val seenKeys = mutableSetOf<String>()
        val targetCompact = modelKey.replace(" ", "")
        val compatible = mutableListOf<CompatibleComboModel>()
        val noteLines = mutableListOf<String>()

        for (line in cleanedLines) {
            val lower = line.lowercase(Locale.US)
            if (isNoteLine(lower) && noteLines.size < 4 && line.length in 24..220) {
                noteLines.add(cleanBulletPrefix(line))
            }

            // Pull bullet/list items or lines mentioning a phone brand
            val stripped = cleanBulletPrefix(line)
            val isBullet = line.startsWith("•") || line.startsWith("-") || line.startsWith("*") ||
                Regex("""^\d{1,2}[.)]\s+""").containsMatchIn(line)

            val candidateChunks = mutableListOf<String>()
            if (stripped.contains(" / ") && PHONE_BRAND_REGEX.containsMatchIn(stripped)) {
                candidateChunks.addAll(stripped.split(" / "))
            } else if (stripped.contains(",") && isBullet && PHONE_BRAND_REGEX.containsMatchIn(stripped)) {
                candidateChunks.addAll(stripped.split(","))
            } else if (isBullet || (stripped.length <= 72 && PHONE_BRAND_REGEX.containsMatchIn(stripped))) {
                candidateChunks.add(stripped)
            } else {
                // Inline extraction of branded model names inside prose
                val inlineRegex = Regex(
                    """\b((?:OPPO|VIVO|REALME|REDMI|XIAOMI|POCO|SAMSUNG\s+GALAXY|GALAXY|ONEPLUS|IQOO|MOTOROLA|MOTO|INFINIX|TECNO|ITEL|HONOR|NOKIA|NOTHING|CMF|LAVA|GOOGLE\s+PIXEL|PIXEL)\s+[A-Z0-9][A-Za-z0-9+ ]{0,24}?)(?=\s*(?:[,.;:()/\n]|and\b|or\b|is\b|are\b|has\b|with\b|also\b|share|same|combo|folder|display|lcd|oled|screen|touch|battery|charging|$))""",
                    RegexOption.IGNORE_CASE
                )
                inlineRegex.findAll(stripped).forEach { m ->
                    candidateChunks.add(m.groupValues[1])
                }
            }

            for (rawChunk in candidateChunks) {
                val cand = normalizeCandidateModel(rawChunk) ?: continue
                val candKey = normalizeModelKey(cand)
                val candCompact = candKey.replace(" ", "")
                if (candCompact.length < 4 || candCompact == targetCompact) continue
                if (!seenKeys.add(candKey)) continue

                val confidence = inferConfidence(line)
                val shortNote = extractShortNote(line, cand)
                compatible.add(CompatibleComboModel(cand, confidence, shortNote))
                if (compatible.size >= 24) break
            }
            if (compatible.size >= 24) break
        }

        // Build clean excerpt (skip very short nav lines)
        val excerpt = cleanedLines
            .filter { it.length >= 20 }
            .take(18)
            .joinToString("\n")
            .take(2400)

        return DisplayComboResult(
            modelKey = modelKey,
            displayModel = displayModel,
            partType = partType,
            panelSummary = panelSummary,
            compatibleModels = compatible,
            notes = noteLines.distinct().joinToString("\n"),
            rawExcerpt = excerpt,
            sourceUrl = sourceUrl,
            updatedAtMs = timestampMs,
            fromCache = false
        )
    }

    private fun isUiNoiseLine(line: String): Boolean {
        val lower = line.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://")) return true
        if (lower.length <= 2) return true
        return UI_NOISE_PATTERNS.any { lower == it || (lower.length < 42 && lower.contains(it)) }
    }

    private fun isNoteLine(lower: String): Boolean {
        return lower.contains("connector") ||
            lower.contains("flex") ||
            lower.contains("frame") ||
            lower.contains("fingerprint") ||
            lower.contains("bezel") ||
            lower.contains("resolution") ||
            lower.contains("ic ") ||
            lower.contains("brightness") ||
            lower.contains("not compatible") ||
            lower.contains("difference") ||
            lower.contains("verify")
    }

    private fun cleanBulletPrefix(line: String): String {
        return line
            .replace(Regex("""^[•\-*▪▸→]\s*"""), "")
            .replace(Regex("""^\d{1,2}[.)]\s+"""), "")
            .trim()
    }

    private fun normalizeCandidateModel(chunk: String): String? {
        var s = chunk.trim()
            .substringBefore(':')
            .substringBefore('–')
            .substringBefore(" - ")
            .substringBefore('(')
            .trim()
            .replace(Regex("""\s+(?:4G|5G)\s+combo$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:combo|folder|display|lcd|oled|screen|touch|battery|charging|board|models?|compatible|universal|original|same|exact|fits?)\b""", RegexOption.IGNORE_CASE), "")
            .replace(MULTI_SPACE, " ")
            .trim(' ', ',', '.', ';', '-', '/', '*')

        if (s.length !in 4..34) return null
        if (!PHONE_BRAND_REGEX.containsMatchIn(s)) return null
        if (s.count { it.isDigit() } == 0 && !s.contains("Lite", ignoreCase = true) && !s.contains("Pro", ignoreCase = true) && !s.contains("Note", ignoreCase = true)) {
            return null
        }
        val words = s.split(' ')
        if (words.size > 5) return null
        return s.split(' ').joinToString(" ") { w ->
            when {
                w.uppercase(Locale.US) in setOf("OPPO", "VIVO", "IQOO", "CMF", "ZTE", "LG", "SE", "FE", "GT", "4G", "5G", "HD", "FHD") -> w.uppercase(Locale.US)
                w.any { it.isDigit() } && w.length <= 5 -> w.uppercase(Locale.US)
                else -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            }
        }
    }

    private fun inferConfidence(contextLine: String): ComboConfidence {
        val lower = contextLine.lowercase(Locale.US)
        return when {
            lower.contains("exact") || lower.contains("direct") || lower.contains("100%") || lower.contains("same combo") || lower.contains("same lcd") || lower.contains("universal") ->
                ComboConfidence.DIRECT_FIT
            lower.contains("frame") || lower.contains("bezel") || lower.contains("housing") ->
                ComboConfidence.SAME_FRAME
            else -> ComboConfidence.VERIFY_FLEX
        }
    }

    private fun extractShortNote(line: String, modelName: String): String {
        val after = when {
            line.contains('(') && line.contains(')') -> line.substringAfter('(').substringBefore(')').trim()
            line.contains(':') -> line.substringAfter(':').trim()
            line.contains(" - ") -> line.substringAfter(" - ").trim()
            line.contains('–') -> line.substringAfter('–').trim()
            else -> ""
        }
        if (after.length in 3..80 && !after.equals(modelName, ignoreCase = true)) {
            return after
        }
        return ""
    }

    fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diffSec = ((nowMs - timestampMs).coerceAtLeast(0L)) / 1000L
        return when {
            diffSec < 60L -> "Just now"
            diffSec < 3600L -> "${diffSec / 60L}m ago"
            diffSec < 86_400L -> "${diffSec / 3600L}h ago"
            diffSec < 86_400L * 30L -> "${diffSec / 86_400L}d ago"
            else -> "${diffSec / (86_400L * 30L)}mo ago"
        }
    }

    fun resultToEntity(result: DisplayComboResult): DisplayComboEntity {
        val arr = JSONArray()
        result.compatibleModels.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("name", item.name)
                    put("confidence", item.confidence.name)
                    put("note", item.note)
                }
            )
        }
        return DisplayComboEntity(
            cacheKey = buildCacheKey(result.modelKey, result.partType),
            modelKey = result.modelKey,
            displayModel = result.displayModel,
            partType = result.partType.id,
            panelSummary = result.panelSummary,
            compatibleModelsJson = arr.toString(),
            notes = result.notes,
            rawExcerpt = result.rawExcerpt,
            sourceUrl = result.sourceUrl,
            updatedAtMs = result.updatedAtMs
        )
    }

    fun entityToResult(entity: DisplayComboEntity, fromCache: Boolean): DisplayComboResult {
        val models = mutableListOf<CompatibleComboModel>()
        try {
            val arr = JSONArray(entity.compatibleModelsJson)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isEmpty()) continue
                val confName = o.optString("confidence")
                val conf = ComboConfidence.entries.firstOrNull { it.name == confName } ?: ComboConfidence.VERIFY_FLEX
                models.add(CompatibleComboModel(name = name, confidence = conf, note = o.optString("note")))
            }
        } catch (_: Exception) {
        }
        return DisplayComboResult(
            modelKey = entity.modelKey,
            displayModel = entity.displayModel,
            partType = ComboPartType.fromId(entity.partType),
            panelSummary = entity.panelSummary,
            compatibleModels = models,
            notes = entity.notes,
            rawExcerpt = entity.rawExcerpt,
            sourceUrl = entity.sourceUrl,
            updatedAtMs = entity.updatedAtMs,
            fromCache = fromCache
        )
    }
}
